package com.anicodis.auctionhouse.auction;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "bids")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
public class Bid {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "auction_id", nullable = false)
    private Long auctionId;

    @Column(name = "bidder_id", nullable = false)
    private Long bidderId;

    @Column(name = "amount_cents", nullable = false)
    private long amountCents;

    @Column(name = "request_id", nullable = false)
    private String requestId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Bid(Long auctionId, Long bidderId, long amountCents, String requestId) {
        this.auctionId = auctionId;
        this.bidderId = bidderId;
        this.amountCents = amountCents;
        this.requestId = requestId;
        this.createdAt = Instant.now();
    }

}
