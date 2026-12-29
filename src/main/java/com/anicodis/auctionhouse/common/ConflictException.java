package com.anicodis.auctionhouse.common;

/**
 * The request is well-formed, but the current state of the data doesn't allow it.
 */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
