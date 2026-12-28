package com.anicodis.auctionhouse.wallet;

import com.anicodis.auctionhouse.TestcontainersConfiguration;
import com.anicodis.auctionhouse.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ReserveReleaseTest {

    @Autowired
    private UserService userService;

    @Autowired
    private WalletService walletService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransferRepository transferRepository;

    @Test
    void reserveMovesMoneyFromMainToReserve() {
        Long aliceId = createUserWithBalance(100);
        String requestId = newRequestId();

        walletService.reserve(aliceId, 30, requestId);

        assertBalances(aliceId, 70, 30);
        assertSingleTransfer(requestId, TransferType.RESERVE, 30,
                findAccount(aliceId, AccountType.MAIN), findAccount(aliceId, AccountType.RESERVE));
    }

    @Test
    void releaseMovesMoneyBackToMain() {
        Long aliceId = createUserWithBalance(100);
        walletService.reserve(aliceId, 30, newRequestId());
        String requestId = newRequestId();

        walletService.release(aliceId, 30, requestId);

        assertBalances(aliceId, 100, 0);
        assertSingleTransfer(requestId, TransferType.RELEASE, 30,
                findAccount(aliceId, AccountType.RESERVE), findAccount(aliceId, AccountType.MAIN));
    }

    @Test
    void cannotReserveMoreThanMainBalance() {
        Long aliceId = createUserWithBalance(100);
        String requestId = newRequestId();

        assertThatThrownBy(() -> walletService.reserve(aliceId, 150, requestId))
                .isInstanceOf(InsufficientFundsException.class);

        assertBalances(aliceId, 100, 0);
        assertThat(transferRepository.findTransfersByRequestId(requestId)).isEmpty();
    }

    @Test
    void cannotReleaseMoreThanReservedBalance() {
        Long aliceId = createUserWithBalance(100);
        walletService.reserve(aliceId, 30, newRequestId());
        String requestId = newRequestId();

        assertThatThrownBy(() -> walletService.release(aliceId, 50, requestId))
                .isInstanceOf(InsufficientFundsException.class);

        assertBalances(aliceId, 70, 30);
        assertThat(transferRepository.findTransfersByRequestId(requestId)).isEmpty();
    }

    @Test
    void repeatedReserveMovesMoneyOnlyOnce() {
        Long aliceId = createUserWithBalance(100);
        String requestId = newRequestId();

        walletService.reserve(aliceId, 30, requestId);
        walletService.reserve(aliceId, 30, requestId);

        assertBalances(aliceId, 70, 30);
    }

    @Test
    void repeatedReleaseMovesMoneyOnlyOnce() {
        Long aliceId = createUserWithBalance(100);
        walletService.reserve(aliceId, 60, newRequestId());
        String requestId = newRequestId();

        walletService.release(aliceId, 30, requestId);
        walletService.release(aliceId, 30, requestId);

        assertBalances(aliceId, 70, 30);
    }

    @Test
    void simultaneousReservesCannotSpendTheSameMoneyTwice() throws Exception {
        Long aliceId = createUserWithBalance(100);
        List<Callable<Boolean>> reserves = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            reserves.add(() -> {
                try {
                    walletService.reserve(aliceId, 30, newRequestId());
                    return true;
                } catch (InsufficientFundsException e) {
                    return false;
                }
            });
        }

        List<Boolean> results = runInParallel(reserves);

        // 100 is enough for three reserves of 30.
        assertThat(results).filteredOn(succeeded -> succeeded).hasSize(3);
        assertBalances(aliceId, 10, 90);
    }

    @Test
    void simultaneousReservesAndReleasesDoNotDeadlock() throws Exception {
        Long aliceId = createUserWithBalance(1_000);
        walletService.reserve(aliceId, 500, newRequestId());
        List<Callable<Boolean>> movements = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            movements.add(() -> {
                walletService.reserve(aliceId, 1, newRequestId());
                return true;
            });
            movements.add(() -> {
                walletService.release(aliceId, 1, newRequestId());
                return true;
            });
        }

        runInParallel(movements);

        assertBalances(aliceId, 500, 500);
    }

    private Long createUserWithBalance(long amountCents) {
        Long userId = userService.createUser("Alice").getId();
        walletService.deposit(userId, amountCents, newRequestId());
        return userId;
    }

    private String newRequestId() {
        return UUID.randomUUID().toString();
    }

    private <T> List<T> runInParallel(List<Callable<T>> tasks) throws Exception {
        List<T> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            for (Future<T> result : executor.invokeAll(tasks)) {
                results.add(result.get());
            }
        }
        return results;
    }

    private void assertBalances(Long userId, long expectedMain, long expectedReserve) {
        assertThat(findAccount(userId, AccountType.MAIN).getBalanceCents()).isEqualTo(expectedMain);
        assertThat(findAccount(userId, AccountType.RESERVE).getBalanceCents()).isEqualTo(expectedReserve);
    }

    private void assertSingleTransfer(String requestId, TransferType type, long amountCents, Account from, Account to) {
        List<Transfer> transfers = transferRepository.findTransfersByRequestId(requestId);
        assertThat(transfers).hasSize(1);
        Transfer transfer = transfers.getFirst();
        assertThat(transfer.getTransferType()).isEqualTo(type);
        assertThat(transfer.getAmountCents()).isEqualTo(amountCents);
        assertThat(transfer.getFromAccountId()).isEqualTo(from.getId());
        assertThat(transfer.getToAccountId()).isEqualTo(to.getId());
    }

    private Account findAccount(Long userId, AccountType type) {
        return accountRepository.findByUserIdAndAccountType(userId, type).orElseThrow();
    }
}
