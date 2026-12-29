package com.anicodis.auctionhouse.auction;

import java.time.Instant;

/**
 * @param highestBidCents null until someone bids
 */
record AuctionResponse(Long id,
                       Long sellerId,
                       String title,
                       String description,
                       long startingPriceCents,
                       Long highestBidCents,
                       AuctionState state,
                       Instant endTime) {
}
