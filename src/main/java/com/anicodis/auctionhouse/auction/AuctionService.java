package com.anicodis.auctionhouse.auction;

import com.anicodis.auctionhouse.common.ConflictException;
import com.anicodis.auctionhouse.common.NotFoundException;
import com.anicodis.auctionhouse.wallet.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AuctionService {

    private final BidRepository bidRepository;
    private final AuctionRepository auctionRepository;
    private final WalletService walletService;

    @Transactional
    public Long createAuction(Long sellerId, String title, String description, long startingPriceCents, Instant endTime) {
        Auction auction = new Auction(sellerId, title, description, startingPriceCents, endTime);
        return auctionRepository.save(auction).getId();
    }

    @Transactional(readOnly = true)
    public AuctionResponse getAuction(Long auctionId) {
        Auction auction = auctionRepository.findById(auctionId)
                .orElseThrow(() -> new NotFoundException("Auction not found"));
        return toResponses(List.of(auction)).getFirst();
    }

    @Transactional(readOnly = true)
    public List<AuctionResponse> getActiveAuctionsAfter(Instant lastEndTime, Long lastId) {
        return toResponses(auctionRepository.findActiveAfter(lastEndTime, lastId));
    }

    private List<AuctionResponse> toResponses(List<Auction> auctions) {
        // Load all highest bids with one query, not one query per auction.
        List<Long> highestBidIds = auctions.stream().map(Auction::getHighestBidId).filter(Objects::nonNull).toList();
        Map<Long, Long> amountsByBidId = bidRepository.findAllById(highestBidIds).stream()
                .collect(Collectors.toMap(Bid::getId, Bid::getAmountCents));

        return auctions.stream()
                .map(auction -> new AuctionResponse(
                        auction.getId(),
                        auction.getSellerId(),
                        auction.getTitle(),
                        auction.getDescription(),
                        auction.getStartingPriceCents(),
                        amountsByBidId.get(auction.getHighestBidId()),
                        auction.getState(),
                        auction.getEndTime()))
                .toList();
    }

    @Transactional
    public void placeBid(Long auctionId, Long bidderId, long amountCents, String requestId) {
        Auction auction = auctionRepository.findForUpdateById(auctionId)
                .orElseThrow(() -> new NotFoundException("Auction not found"));

        Optional<Bid> existingBid = bidRepository.findByRequestId(requestId);
        if (existingBid.isPresent()) {
            Bid saved = existingBid.get();
            if (saved.getAuctionId().equals(auctionId)
                    && saved.getBidderId().equals(bidderId)
                    && saved.getAmountCents() == amountCents) {
                return;
            }
            throw new ConflictException("Request ID already used for a different bid: " + requestId);
        }

        if (!auction.isOpenAt(Instant.now())) {
            throw new ConflictException("Auction is closed");
        }

        if (bidderId.equals(auction.getSellerId())) {
            throw new ConflictException("Seller cannot bid on their own auction");
        }

        if (auction.getHighestBidId() != null) {
            Bid highestBid = bidRepository.findById(auction.getHighestBidId())
                    .orElseThrow(() -> new IllegalArgumentException("Highest bid not found"));
            if (amountCents <= highestBid.getAmountCents()) {
                throw new ConflictException("Bid amount must be higher than the current highest bid");
            }
            walletService.lockWallets(highestBid.getBidderId(), bidderId);
            walletService.release(highestBid.getBidderId(), highestBid.getAmountCents(), highestBid.getRequestId());
        } else if (amountCents < auction.getStartingPriceCents()) {
            throw new ConflictException("Bid amount must be at least the starting price");
        }

        Bid bid = new Bid(auctionId, bidderId, amountCents, requestId);
        bidRepository.save(bid);

        auction.setHighestBid(bid.getId());

        walletService.reserve(bidderId, amountCents, requestId);
    }

    @Transactional
    public void closeAuction(Long auctionId) {
        Optional<Auction> unlockedAuction = auctionRepository.findForUpdateSkipLockedById(auctionId);
        if (unlockedAuction.isEmpty()) {
            return;
        }
        Auction auction = unlockedAuction.get();

        if (auction.getState() == AuctionState.CLOSED) {
            return;
        }

        if (auction.getEndTime().isAfter(Instant.now())) {
            throw new IllegalArgumentException("Auction has not ended yet");
        }

        if (auction.getHighestBidId() != null) {
            Bid highestBid = bidRepository.findById(auction.getHighestBidId())
                    .orElseThrow(() -> new IllegalArgumentException("Highest bid not found"));
            walletService.pay(highestBid.getBidderId(), auction.getSellerId(), highestBid.getAmountCents(), highestBid.getRequestId());
        }

        auction.close();
    }

}
