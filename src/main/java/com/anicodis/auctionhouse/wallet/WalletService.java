package com.anicodis.auctionhouse.wallet;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WalletService {

    private final AccountRepository accountRepository;

    @Transactional
    public void openAccounts(Long userId) {
        Account mainAccount = new Account(userId, AccountType.MAIN);
        accountRepository.save(mainAccount);
        Account reserveAccount = new Account(userId, AccountType.RESERVE);
        accountRepository.save(reserveAccount);
    }
}
