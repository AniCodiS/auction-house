package com.anicodis.auctionhouse.wallet;

import com.anicodis.auctionhouse.common.ConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class WalletService {

    private final AccountRepository accountRepository;
    private final TransferRepository transferRepository;

    @Transactional(readOnly = true)
    public WalletBalance getBalance(Long userId) {
        Map<AccountType, Long> balances = accountRepository.findByUserId(userId).stream()
                .collect(Collectors.toMap(Account::getAccountType, Account::getBalanceCents));
        return new WalletBalance(balances.get(AccountType.MAIN), balances.get(AccountType.RESERVE));
    }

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

        transfer(externalAccount, mainAccount, amountCents, TransferType.DEPOSIT, requestId);
    }

    @Transactional
    public void reserve(Long userId, long amountCents, String requestId) {
        Account mainAccount = lockAccount(userId, AccountType.MAIN);
        Account reserveAccount = lockAccount(userId, AccountType.RESERVE);

        transfer(mainAccount, reserveAccount, amountCents, TransferType.RESERVE, requestId);
    }

    @Transactional
    public void release(Long userId, long amountCents, String requestId) {
        Account mainAccount = lockAccount(userId, AccountType.MAIN);
        Account reserveAccount = lockAccount(userId, AccountType.RESERVE);

        transfer(reserveAccount, mainAccount, amountCents, TransferType.RELEASE, requestId);
    }

    @Transactional
    public void pay(Long buyerId, Long sellerId, long amountCents, String requestId) {
        if (buyerId.equals(sellerId)) {
            throw new IllegalArgumentException("Buyer and seller cannot be the same user");
        }

        Account sellerMainAccount = lockAccount(sellerId, AccountType.MAIN);
        Account buyerReserveAccount = lockAccount(buyerId, AccountType.RESERVE);

        transfer(buyerReserveAccount, sellerMainAccount, amountCents, TransferType.PAY, requestId);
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
        throw new ConflictException("Conflicting transfer exists for requestId: " + requestId);
    }

    // Always lock in this order to avoid deadlocks: EXTERNAL, MAIN, RESERVE.
    private Account lockAccount(Long userId, AccountType type) {
        return accountRepository.findForUpdateByUserIdAndAccountType(userId, type)
                .orElseThrow(() -> new IllegalArgumentException(type + " account not found for user: " + userId));
    }

    private void transfer(Account fromAccount, Account toAccount, long amountCents, TransferType type, String requestId) {
        if (isAlreadyProcessed(requestId, type, fromAccount.getId(), toAccount.getId(), amountCents)) {
            return; // Idempotent: transfer already exists
        }

        fromAccount.debit(amountCents);
        toAccount.credit(amountCents);

        Transfer transfer = new Transfer(fromAccount.getId(), toAccount.getId(), amountCents, type, requestId);
        transferRepository.save(transfer);
    }

    @Transactional
    public void lockWallets(Long firstUserId, Long secondUserId) {
        Long smallerId = Math.min(firstUserId, secondUserId);
        Long largerId = Math.max(firstUserId, secondUserId);

        lockAccount(smallerId, AccountType.MAIN);
        lockAccount(largerId, AccountType.MAIN);
        lockAccount(smallerId, AccountType.RESERVE);
        lockAccount(largerId, AccountType.RESERVE);
    }
}
