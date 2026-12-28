package com.anicodis.auctionhouse.wallet;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface TransferRepository extends JpaRepository<Transfer, Long> {
    List<Transfer> findTransfersByRequestId(String requestId);

    Optional<Transfer> findTransferByRequestIdAndTransferType(String requestId, TransferType transferType);
}
