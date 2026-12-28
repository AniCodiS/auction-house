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

    @Transactional
    public void reserve(Long userId, long amountCents, String requestId) {
        Account mainAccount = accountRepository.findForUpdateByUserIdAndAccountType(userId, AccountType.MAIN)
                .orElseThrow(() -> new IllegalArgumentException("Main account not found for user: " + userId));
        Account reserveAccount = accountRepository.findForUpdateByUserIdAndAccountType(userId, AccountType.RESERVE)
                .orElseThrow(() -> new IllegalArgumentException("Reserve account not found for user: " + userId));

        Optional<Transfer> existingTransfer = transferRepository.findTransferByRequestIdAndTransferType(requestId, TransferType.RESERVE);

        if (existingTransfer.isPresent()) {
            if (existingTransfer.get().getFromAccountId().equals(mainAccount.getId()) &&
                    existingTransfer.get().getToAccountId().equals(reserveAccount.getId()) &&
                    existingTransfer.get().getAmountCents() == amountCents) {
                return; // Idempotent: transfer already exists
            } else {
                throw new IllegalArgumentException(("Conflicting transfer exists for requestId: " + requestId));
            }
        }

        mainAccount.debit(amountCents);
        reserveAccount.credit(amountCents);

        Transfer transfer = new Transfer(mainAccount.getId(), reserveAccount.getId(), amountCents, TransferType.RESERVE, requestId);
        transferRepository.save(transfer);
    }

    @Transactional
    public void release(Long userId, long amountCents, String requestId) {
        Account mainAccount = accountRepository.findForUpdateByUserIdAndAccountType(userId, AccountType.MAIN)
                .orElseThrow(() -> new IllegalArgumentException("Main account not found for user: " + userId));
        Account reserveAccount = accountRepository.findForUpdateByUserIdAndAccountType(userId, AccountType.RESERVE)
                .orElseThrow(() -> new IllegalArgumentException("Reserve account not found for user: " + userId));

        Optional<Transfer> existingTransfer = transferRepository.findTransferByRequestIdAndTransferType(requestId, TransferType.RELEASE);

        if (existingTransfer.isPresent()) {
            if (existingTransfer.get().getFromAccountId().equals(reserveAccount.getId()) &&
                    existingTransfer.get().getToAccountId().equals(mainAccount.getId()) &&
                    existingTransfer.get().getAmountCents() == amountCents) {
                return; // Idempotent: transfer already exists
            } else {
                throw new IllegalArgumentException(("Conflicting transfer exists for requestId: " + requestId));
            }
        }

        reserveAccount.debit(amountCents);
        mainAccount.credit(amountCents);

        Transfer transfer = new Transfer(reserveAccount.getId(), mainAccount.getId(), amountCents, TransferType.RELEASE, requestId);
        transferRepository.save(transfer);
    }
}
