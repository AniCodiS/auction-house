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
        Account externalAccount = lockAccount(null, AccountType.EXTERNAL);
        Account mainAccount = lockAccount(userId, AccountType.MAIN);

        if (isAlreadyProcessed(requestId, TransferType.DEPOSIT, externalAccount.getId(), mainAccount.getId(), amountCents)) {
            return; // Idempotent: transfer already exists
        }

        externalAccount.debit(amountCents);
        mainAccount.credit(amountCents);

        Transfer transfer = new Transfer(externalAccount.getId(), mainAccount.getId(), amountCents, TransferType.DEPOSIT, requestId);
        transferRepository.save(transfer);
    }

    @Transactional
    public void reserve(Long userId, long amountCents, String requestId) {
        Account mainAccount = lockAccount(userId, AccountType.MAIN);
        Account reserveAccount = lockAccount(userId, AccountType.RESERVE);

        if (isAlreadyProcessed(requestId, TransferType.RESERVE, mainAccount.getId(), reserveAccount.getId(), amountCents)) {
            return; // Idempotent: transfer already exists
        }

        mainAccount.debit(amountCents);
        reserveAccount.credit(amountCents);

        Transfer transfer = new Transfer(mainAccount.getId(), reserveAccount.getId(), amountCents, TransferType.RESERVE, requestId);
        transferRepository.save(transfer);
    }

    @Transactional
    public void release(Long userId, long amountCents, String requestId) {
        Account mainAccount = lockAccount(userId, AccountType.MAIN);
        Account reserveAccount = lockAccount(userId, AccountType.RESERVE);

        if (isAlreadyProcessed(requestId, TransferType.RELEASE, reserveAccount.getId(), mainAccount.getId(), amountCents)) {
            return; // Idempotent: transfer already exists
        }

        reserveAccount.debit(amountCents);
        mainAccount.credit(amountCents);

        Transfer transfer = new Transfer(reserveAccount.getId(), mainAccount.getId(), amountCents, TransferType.RELEASE, requestId);
        transferRepository.save(transfer);
    }

    private boolean isAlreadyProcessed(String requestId, TransferType type, Long fromAccountId, Long toAccountId, long amountCents) {
        Optional<Transfer> existingTransfer = transferRepository.findTransferByRequestIdAndTransferType(requestId, type);

        if (existingTransfer.isEmpty()) {
            return false;
        }
        if (existingTransfer.get().getFromAccountId().equals(fromAccountId) &&
                existingTransfer.get().getToAccountId().equals(toAccountId) &&
                existingTransfer.get().getAmountCents() == amountCents) {
            return true;
        }
        throw new IllegalArgumentException("Conflicting transfer exists for requestId: " + requestId);
    }

    private Account lockAccount(Long userId, AccountType type) {
        return accountRepository.findForUpdateByUserIdAndAccountType(userId, type)
                .orElseThrow(() -> new IllegalArgumentException(type + " account not found for user: " + userId));
    }
}
