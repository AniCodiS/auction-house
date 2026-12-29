package com.anicodis.auctionhouse.auction;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

interface BidRepository extends JpaRepository<Bid, Long> {

    Optional<Bid> findByRequestId(String requestId);
}
