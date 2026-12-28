package com.anicodis.auctionhouse.wallet;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface AccountRepository extends JpaRepository<Account, Long> {
    List<Account> findByUserId(Long userId);
}
