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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PayTest {

    @Autowired
    private UserService userService;

    @Autowired
    private WalletService walletService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransferRepository transferRepository;

    @Test
    void moneyOnlyMovesDuringWholeAuction() {
        long externalBefore = findAccount(null, AccountType.EXTERNAL).getBalanceCents();
        Long aliceId = createUserWithBalance("Alice", 100);
        Long bobId = createUserWithBalance("Bob", 100);
        Long carolId = createUser("Carol");

        walletService.reserve(aliceId, 30, newRequestId());
        walletService.reserve(bobId, 40, newRequestId());
        walletService.release(aliceId, 30, newRequestId());
        walletService.pay(bobId, carolId, 40, newRequestId());

        assertBalances(aliceId, 100, 0);
        assertBalances(bobId, 60, 0);
        assertBalances(carolId, 40, 0);
        assertThat(findAccount(null, AccountType.EXTERNAL).getBalanceCents()).isEqualTo(externalBefore - 200);
    }

    @Test
    void payRecordsTransferFromBuyerReserveToSellerMain() {
        Long bobId = createUserWithReserve("Bob", 100, 40);
        Long carolId = createUser("Carol");
        String requestId = newRequestId();

        walletService.pay(bobId, carolId, 40, requestId);

        List<Transfer> transfers = transferRepository.findTransfersByRequestId(requestId);
        assertThat(transfers).hasSize(1);
        Transfer transfer = transfers.getFirst();
        assertThat(transfer.getTransferType()).isEqualTo(TransferType.PAY);
        assertThat(transfer.getAmountCents()).isEqualTo(40);
        assertThat(transfer.getFromAccountId()).isEqualTo(findAccount(bobId, AccountType.RESERVE).getId());
        assertThat(transfer.getToAccountId()).isEqualTo(findAccount(carolId, AccountType.MAIN).getId());
    }

    @Test
    void cannotPayMoreThanReservedBalance() {
        Long bobId = createUserWithReserve("Bob", 100, 40);
        Long carolId = createUser("Carol");
        String requestId = newRequestId();

        assertThatThrownBy(() -> walletService.pay(bobId, carolId, 50, requestId))
                .isInstanceOf(InsufficientFundsException.class);

        assertBalances(bobId, 60, 40);
        assertBalances(carolId, 0, 0);
        assertThat(transferRepository.findTransfersByRequestId(requestId)).isEmpty();
    }

    @Test
    void repeatedPayMovesMoneyOnlyOnce() {
        Long bobId = createUserWithReserve("Bob", 100, 80);
        Long carolId = createUser("Carol");
        String requestId = newRequestId();

        walletService.pay(bobId, carolId, 40, requestId);
        walletService.pay(bobId, carolId, 40, requestId);

        assertBalances(bobId, 20, 40);
        assertBalances(carolId, 40, 0);
    }

    @Test
    void buyerCannotPayThemselves() {
        Long bobId = createUserWithReserve("Bob", 100, 40);

        assertThatThrownBy(() -> walletService.pay(bobId, bobId, 40, newRequestId()))
                .isInstanceOf(IllegalArgumentException.class);

        assertBalances(bobId, 60, 40);
    }

    @Test
    void simultaneousPaysAndReservesDoNotDeadlock() throws Exception {
        Long bobId = createUserWithReserve("Bob", 1_000, 500);
        Long carolId = createUserWithReserve("Carol", 1_000, 500);
        List<Runnable> movements = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            movements.add(() -> walletService.pay(bobId, carolId, 1, newRequestId()));
            movements.add(() -> walletService.reserve(carolId, 1, newRequestId()));
            movements.add(() -> walletService.pay(carolId, bobId, 1, newRequestId()));
            movements.add(() -> walletService.reserve(bobId, 1, newRequestId()));
        }

        runInParallel(movements);

        // Each user reserves 100, pays 100 and receives 100, so nothing changes overall.
        assertBalances(bobId, 500, 500);
        assertBalances(carolId, 500, 500);
    }

    private Long createUser(String name) {
        return userService.createUser(name).getId();
    }

    private Long createUserWithBalance(String name, long amountCents) {
        Long userId = createUser(name);
        walletService.deposit(userId, amountCents, newRequestId());
        return userId;
    }

    private Long createUserWithReserve(String name, long depositCents, long reserveCents) {
        Long userId = createUserWithBalance(name, depositCents);
        walletService.reserve(userId, reserveCents, newRequestId());
        return userId;
    }

    private String newRequestId() {
        return UUID.randomUUID().toString();
    }

    private void runInParallel(List<Runnable> tasks) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Future<?>> results = new ArrayList<>();
            for (Runnable task : tasks) {
                results.add(executor.submit(task));
            }
            for (Future<?> result : results) {
                result.get();
            }
        } finally {
            // After a failure, skip the tasks that haven't started yet.
            executor.shutdownNow();
        }
    }

    private void assertBalances(Long userId, long expectedMain, long expectedReserve) {
        assertThat(findAccount(userId, AccountType.MAIN).getBalanceCents()).isEqualTo(expectedMain);
        assertThat(findAccount(userId, AccountType.RESERVE).getBalanceCents()).isEqualTo(expectedReserve);
    }

    private Account findAccount(Long userId, AccountType type) {
        return accountRepository.findByUserIdAndAccountType(userId, type).orElseThrow();
    }
}
