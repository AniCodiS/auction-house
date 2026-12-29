package com.anicodis.auctionhouse.auction;

import com.anicodis.auctionhouse.TestcontainersConfiguration;
import com.anicodis.auctionhouse.user.UserService;
import com.anicodis.auctionhouse.wallet.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ListAuctionsTest {

    @Autowired
    private UserService userService;

    @Autowired
    private WalletService walletService;

    @Autowired
    private AuctionService auctionService;

    @Autowired
    private AuctionRepository auctionRepository;

    @Test
    void auctionsEndingAtTheSameTimeAreNotLostBetweenPages() {
        Instant endTime = daysFromNow(1000);
        List<Long> createdIds = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            createdIds.add(createAuction(endTime));
        }

        List<AuctionResponse> firstPage = auctionService.getActiveAuctionsAfter(endTime, 0L);
        AuctionResponse last = firstPage.getLast();
        List<AuctionResponse> secondPage = auctionService.getActiveAuctionsAfter(last.endTime(), last.id());

        assertThat(firstPage).hasSize(20);
        List<Long> listedIds = new ArrayList<>(idsOf(firstPage));
        listedIds.addAll(idsOf(secondPage.subList(0, 5)));
        assertThat(listedIds).containsExactlyElementsOf(createdIds);
    }

    @Test
    void onlyActiveAuctionsAreListedSoonestFirst() {
        Instant start = daysFromNow(2000);
        Long lateId = createAuction(start.plusSeconds(20));
        Long closedId = createAuction(start.plusSeconds(15));
        Long earlyId = createAuction(start.plusSeconds(10));
        closeAuction(closedId);

        List<AuctionResponse> auctions = auctionService.getActiveAuctionsAfter(start, 0L);

        assertThat(idsOf(auctions)).containsExactly(earlyId, lateId);
    }

    @Test
    void listShowsHighestBidOfEachAuction() {
        Instant start = daysFromNow(3000);
        Long lampId = createAuction(start.plusSeconds(1));
        createAuction(start.plusSeconds(2));
        Long clockId = createAuction(start.plusSeconds(3));
        Long aliceId = userService.createUser("Alice").getId();
        walletService.deposit(aliceId, 100, newRequestId());
        auctionService.placeBid(lampId, aliceId, 30, newRequestId());
        auctionService.placeBid(clockId, aliceId, 40, newRequestId());

        List<AuctionResponse> auctions = auctionService.getActiveAuctionsAfter(start, 0L);

        assertThat(auctions).extracting(AuctionResponse::highestBidCents).containsExactly(30L, null, 40L);
    }

    // Each test uses its own far-away end times, so auctions from other tests don't get into its list.
    private Instant daysFromNow(int days) {
        return Instant.now().plus(days, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    }

    private Long createAuction(Instant endTime) {
        Long sellerId = userService.createUser("Seller").getId();
        return auctionService.createAuction(sellerId, "Lamp", "Old brass lamp", 10, endTime);
    }

    private void closeAuction(Long auctionId) {
        Auction auction = auctionRepository.findById(auctionId).orElseThrow();
        auction.close();
        auctionRepository.save(auction);
    }

    private List<Long> idsOf(List<AuctionResponse> auctions) {
        return auctions.stream().map(AuctionResponse::id).toList();
    }

    private String newRequestId() {
        return UUID.randomUUID().toString();
    }
}
