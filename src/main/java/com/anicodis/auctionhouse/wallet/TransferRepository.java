package com.anicodis.auctionhouse.wallet;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface TransferRepository extends JpaRepository<Transfer, Long> {
    List<Transfer> findTransfersByRequestId(String requestId);
}
