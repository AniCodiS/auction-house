package com.anicodis.auctionhouse.wallet;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class WalletService {

    private final AccountRepository accountRepository;
    private final TransferRepository transferRepository;

    @Transactional
    public void openAccounts(Long userId) {
        Account mainAccount = new Account(userId, AccountType.MAIN);
        accountRepository.save(mainAccount);
        Account reserveAccount = new Account(userId, AccountType.RESERVE);
        accountRepository.save(reserveAccount);
    }

    @Transactional
    public void deposit(Long userId, long amountCents, String requestId) {
        Account externalAccount = accountRepository.findForUpdateByUserIdAndAccountType(null, AccountType.EXTERNAL)
                .orElseThrow(() -> new IllegalArgumentException("External account not found"));
        Account toAccount = accountRepository.findForUpdateByUserIdAndAccountType(userId, AccountType.MAIN)
                .orElseThrow(() -> new IllegalArgumentException("Main account not found for user: " + userId));

        Optional<Transfer> existingTransfer = transferRepository.findTransferByRequestIdAndTransferType(requestId, TransferType.DEPOSIT);

        if (existingTransfer.isPresent()) {
            if (existingTransfer.get().getToAccountId().equals(toAccount.getId()) &&
                    existingTransfer.get().getAmountCents() == amountCents) {
                return; // Idempotent: transfer already exists
            } else {
                throw new IllegalArgumentException(("Conflicting transfer exists for requestId: " + requestId));
            }
        }

        externalAccount.debit(amountCents);
        toAccount.credit(amountCents);

        Transfer transfer = new Transfer(externalAccount.getId(), toAccount.getId(), amountCents, TransferType.DEPOSIT, requestId);
        transferRepository.save(transfer);
    }
}
