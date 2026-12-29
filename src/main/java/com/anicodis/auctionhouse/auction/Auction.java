package com.anicodis.auctionhouse.auction;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "auctions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
public class Auction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "seller_id", nullable = false)
    private Long sellerId;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "description")
    private String description;

    @Column(name = "starting_price_cents", nullable = false)
    private long startingPriceCents;

    @Column(name = "highest_bid_id")
    private Long highestBidId;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false)
    private AuctionState state;

    @Column(name = "end_time", nullable = false)
    private Instant endTime;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Auction(Long sellerId, String title, String description, long startingPriceCents, Instant endTime) {
        this.sellerId = sellerId;
        this.title = title;
        this.description = description;
        this.startingPriceCents = startingPriceCents;
        this.endTime = endTime;
        this.state = AuctionState.ACTIVE;
        this.createdAt = Instant.now();
    }

    public boolean isOpenAt(Instant now) {
        return state == AuctionState.ACTIVE && now.isBefore(endTime);
    }

    public void setHighestBid(Long bidId) {
        this.highestBidId = bidId;
    }

    public void close() {
        if (state == AuctionState.CLOSED) {
            throw new IllegalStateException("Auction is already closed: " + id);
        }
        this.state = AuctionState.CLOSED;
    }

}
