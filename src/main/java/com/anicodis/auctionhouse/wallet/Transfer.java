package com.anicodis.auctionhouse.wallet;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "transfers")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
public class Transfer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "from_account_id", nullable = false)
    private Long fromAccountId;

    @Column(name = "to_account_id", nullable = false)
    private Long toAccountId;

    @Column(name = "amount_cents", nullable = false)
    private long amountCents;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private TransferType transferType;

    @Column(name = "request_id", nullable = false)
    private String requestId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Transfer(Long fromAccountId, Long toAccountId, long amountCents, TransferType transferType, String requestId) {
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amountCents = amountCents;
        this.transferType = transferType;
        this.requestId = requestId;
        this.createdAt = Instant.now();
    }

}
