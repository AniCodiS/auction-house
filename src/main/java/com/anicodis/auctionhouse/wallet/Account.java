package com.anicodis.auctionhouse.wallet;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "accounts")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "balance_cents", nullable = false)
    private long balanceCents;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private AccountType accountType;

    public Account(Long userId, AccountType accountType) {
        this.userId = userId;
        this.accountType = accountType;
    }

    public void credit(long amountCents) {
        if (amountCents <= 0) {
            throw new IllegalArgumentException("Amount to credit must be positive");
        }
        this.balanceCents += amountCents;
    }

    public void debit(long amountCents) {
        if (amountCents <= 0) {
            throw new IllegalArgumentException("Amount to debit must be positive");
        }
        if (amountCents > this.balanceCents && this.accountType != AccountType.EXTERNAL) {
            throw new InsufficientFundsException("Insufficient balance to debit the requested amount");
        }
        this.balanceCents -= amountCents;
    }

}
