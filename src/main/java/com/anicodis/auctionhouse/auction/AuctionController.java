package com.anicodis.auctionhouse.auction;

import com.anicodis.auctionhouse.common.CurrentUserId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/auctions")
@RequiredArgsConstructor
class AuctionController {

    private final AuctionService auctionService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AuctionResponse createAuction(@CurrentUserId Long userId, @Valid @RequestBody CreateAuctionRequest request) {
        Long auctionId = auctionService.createAuction(
                userId, request.title(), request.description(), request.startingPriceCents(), request.endTime());
        return auctionService.getAuction(auctionId);
    }

    /**
     * Returns up to 20 active auctions, the ones ending soonest first. For the next page, send the end time and ID
     * of the last auction received. Without them, the list starts from the beginning.
     */
    @GetMapping
    List<AuctionResponse> getActiveAuctions(@RequestParam(defaultValue = "1970-01-01T00:00:00Z") Instant lastEndTime,
                                            @RequestParam(defaultValue = "0") Long lastId) {
        return auctionService.getActiveAuctionsAfter(lastEndTime, lastId);
    }

    @GetMapping("/{auctionId}")
    AuctionResponse getAuction(@PathVariable Long auctionId) {
        return auctionService.getAuction(auctionId);
    }

    @PostMapping("/{auctionId}/bids")
    AuctionResponse placeBid(@CurrentUserId Long userId,
                             @PathVariable Long auctionId,
                             @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String requestId,
                             @Valid @RequestBody PlaceBidRequest request) {
        auctionService.placeBid(auctionId, userId, request.amountCents(), requestId);
        return auctionService.getAuction(auctionId);
    }

    record CreateAuctionRequest(
            @NotBlank @Size(max = 255) String title,
            @Size(max = 5000) String description,
            @Positive @Max(100_000_000) long startingPriceCents,
            @NotNull @Future Instant endTime) {
    }

    record PlaceBidRequest(@Positive @Max(100_000_000) long amountCents) {
    }
}
