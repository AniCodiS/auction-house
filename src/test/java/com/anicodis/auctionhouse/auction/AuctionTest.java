package com.anicodis.auctionhouse.auction;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuctionTest {

    private final Instant endTime = Instant.now().plus(1, ChronoUnit.HOURS);
    private final Auction auction = new Auction(1L, "Lamp", "Old brass lamp", 10, endTime);

    @Test
    void newAuctionIsActiveWithoutHighestBid() {
        assertThat(auction.getState()).isEqualTo(AuctionState.ACTIVE);
        assertThat(auction.getHighestBidId()).isNull();
    }

    @Test
    void auctionIsOpenOnlyBeforeItsEndTime() {
        assertThat(auction.isOpenAt(endTime.minusMillis(1))).isTrue();
        assertThat(auction.isOpenAt(endTime)).isFalse();
        assertThat(auction.isOpenAt(endTime.plusMillis(1))).isFalse();
    }

    @Test
    void closedAuctionIsNotOpenEvenBeforeItsEndTime() {
        auction.close();

        assertThat(auction.getState()).isEqualTo(AuctionState.CLOSED);
        assertThat(auction.isOpenAt(endTime.minusMillis(1))).isFalse();
    }

    @Test
    void auctionCannotBeClosedTwice() {
        auction.close();

        assertThatThrownBy(auction::close).isInstanceOf(IllegalStateException.class);
    }
}
