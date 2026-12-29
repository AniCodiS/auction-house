package com.anicodis.auctionhouse.wallet;

public record WalletBalance(
        long availableCents,
        long reservedCents) {
}
