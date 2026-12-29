package com.anicodis.auctionhouse.wallet;

import com.anicodis.auctionhouse.common.ConflictException;

public class InsufficientFundsException extends ConflictException {
    public InsufficientFundsException(String message) {
        super(message);
    }
}
