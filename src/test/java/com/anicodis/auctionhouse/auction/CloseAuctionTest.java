package com.anicodis.auctionhouse.auction;

import com.anicodis.auctionhouse.TestcontainersConfiguration;
import com.anicodis.auctionhouse.user.UserService;
import com.anicodis.auctionhouse.wallet.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class CloseAuctionTest {

    @Autowired
    private UserService userService;

    @Autowired
    private WalletService walletService;

    @Autowired
    private AuctionService auctionService;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void winnerPaysSellerAndLoserKeepsMoney() {
        Long sellerId = createUser("Seller");
        Long aliceId = createUserWithBalance("Alice", 100);
        Long bobId = createUserWithBalance("Bob", 100);
        Long auctionId = createAuction(sellerId);
        auctionService.placeBid(auctionId, aliceId, 50, newRequestId());
        auctionService.placeBid(auctionId, bobId, 60, newRequestId());
        endAuction(auctionId);

        auctionService.closeAuction(auctionId);

        assertThat(findState(auctionId)).isEqualTo(AuctionState.CLOSED);
        assertBalances(sellerId, 60, 0);
        assertBalances(bobId, 40, 0);
        assertBalances(aliceId, 100, 0);
    }

    @Test
    void auctionWithoutBidsClosesWithoutPayment() {
        Long sellerId = createUser("Seller");
        Long auctionId = createAuction(sellerId);
        endAuction(auctionId);

        auctionService.closeAuction(auctionId);

        assertThat(findState(auctionId)).isEqualTo(AuctionState.CLOSED);
        assertBalances(sellerId, 0, 0);
    }

    @Test
    void auctionCannotBeClosedBeforeItsEndTime() {
        Long sellerId = createUser("Seller");
        Long aliceId = createUserWithBalance("Alice", 100);
        Long auctionId = createAuction(sellerId);
        auctionService.placeBid(auctionId, aliceId, 50, newRequestId());

        assertThatThrownBy(() -> auctionService.closeAuction(auctionId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not ended");

        assertThat(findState(auctionId)).isEqualTo(AuctionState.ACTIVE);
        assertBalances(aliceId, 50, 50);
        assertBalances(sellerId, 0, 0);
    }

    @Test
    void closingAgainDoesNothing() {
        Long sellerId = createUser("Seller");
        Long aliceId = createUserWithBalance("Alice", 100);
        Long auctionId = createAuction(sellerId);
        auctionService.placeBid(auctionId, aliceId, 50, newRequestId());
        endAuction(auctionId);
        auctionService.closeAuction(auctionId);

        auctionService.closeAuction(auctionId);

        assertBalances(sellerId, 50, 0);
        assertBalances(aliceId, 50, 0);
    }

    @Test
    void concurrentClosesPaySellerOnce() throws Exception {
        Long sellerId = createUser("Seller");
        Long aliceId = createUserWithBalance("Alice", 100);
        Long auctionId = createAuction(sellerId);
        auctionService.placeBid(auctionId, aliceId, 50, newRequestId());
        endAuction(auctionId);

        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                results.add(executor.submit(() -> {
                    start.await();
                    auctionService.closeAuction(auctionId);
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> result : results) {
                result.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(findState(auctionId)).isEqualTo(AuctionState.CLOSED);
        assertBalances(sellerId, 50, 0);
        assertBalances(aliceId, 50, 0);
    }

    @Test
    void lockedAuctionIsSkippedWithoutWaiting() {
        Long auctionId = createAuction(createUser("Seller"));

        try (ExecutorService otherApp = Executors.newSingleThreadExecutor()) {
            // This transaction plays the first copy of the app and keeps the auction locked.
            transactionTemplate.executeWithoutResult(status -> {
                auctionRepository.findForUpdateById(auctionId).orElseThrow();

                Future<?> close = otherApp.submit(() -> auctionService.closeAuction(auctionId));

                // If closeAuction waited for the lock, this would time out.
                assertThatCode(() -> close.get(3, TimeUnit.SECONDS)).doesNotThrowAnyException();
            });
        }

        assertThat(findState(auctionId)).isEqualTo(AuctionState.ACTIVE);
    }

    private Long createAuction(Long sellerId) {
        Instant endTime = Instant.now().plus(1, ChronoUnit.HOURS);
        return auctionRepository.save(new Auction(sellerId, "Lamp", "Old brass lamp", 10, endTime)).getId();
    }

    // Bids need an open auction, so the tests bid first and then move the end time into the past.
    private void endAuction(Long auctionId) {
        jdbcTemplate.update(
                "UPDATE auctions SET end_time = created_at + INTERVAL '1 millisecond' WHERE id = ?", auctionId);
    }

    private AuctionState findState(Long auctionId) {
        return auctionRepository.findById(auctionId).orElseThrow().getState();
    }

    private Long createUser(String name) {
        return userService.createUser(name).getId();
    }

    private Long createUserWithBalance(String name, long amountCents) {
        Long userId = createUser(name);
        walletService.deposit(userId, amountCents, newRequestId());
        return userId;
    }

    private String newRequestId() {
        return UUID.randomUUID().toString();
    }

    private void assertBalances(Long userId, long expectedMain, long expectedReserve) {
        assertThat(findBalance(userId, "MAIN")).isEqualTo(expectedMain);
        assertThat(findBalance(userId, "RESERVE")).isEqualTo(expectedReserve);
    }

    // AccountRepository is private to the wallet package, so read the balance with SQL.
    private long findBalance(Long userId, String type) {
        return jdbcTemplate.queryForObject(
                "SELECT balance_cents FROM accounts WHERE user_id = ? AND type = ?", Long.class, userId, type);
    }
}
