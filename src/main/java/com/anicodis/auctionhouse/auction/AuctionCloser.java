package com.anicodis.auctionhouse.auction;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
class AuctionCloser {

    private final AuctionRepository auctionRepository;
    private final AuctionService auctionService;

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.SECONDS)
    void closeEndedAuctions() {
        for (Long auctionId : auctionRepository.findIdsToClose()) {
            try {
                auctionService.closeAuction(auctionId);
            } catch (RuntimeException e) {
                // One failing auction must not stop the others. The next run tries it again.
                log.error("Could not close auction {}", auctionId, e);
            }
        }
    }
}
