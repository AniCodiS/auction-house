package com.anicodis.auctionhouse.auction;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

interface AuctionRepository extends JpaRepository<Auction, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Auction> findForUpdateById(Long id);

    @Query(value = """
            SELECT * FROM auctions WHERE id = :id FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<Auction> findForUpdateSkipLockedById(Long id);

    @Query(value = """
            SELECT id FROM auctions WHERE end_time < NOW() AND state = 'ACTIVE' ORDER BY end_time LIMIT 100
            """, nativeQuery = true)
    List<Long> findIdsToClose();

    @Query(value = """
            SELECT * FROM auctions
            WHERE state = 'ACTIVE' AND (end_time, id) > (:lastEndTime, :lastId)
            ORDER BY end_time, id
            LIMIT 20""", nativeQuery = true)
    List<Auction> findActiveAfter(Instant lastEndTime, Long lastId);
}
