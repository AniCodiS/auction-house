package com.anicodis.auctionhouse.auction;

import com.anicodis.auctionhouse.TestcontainersConfiguration;
import com.anicodis.auctionhouse.common.ConflictException;
import com.anicodis.auctionhouse.user.UserService;
import com.anicodis.auctionhouse.wallet.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ConcurrentBidsTest {

    private static final int THREADS = 10;
    private static final long INITIAL_BALANCE = 1000;

    @Autowired
    private UserService userService;

    @Autowired
    private WalletService walletService;

    @Autowired
    private AuctionService auctionService;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private BidRepository bidRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void highestOfConcurrentBidsWinsAndOnlyItsMoneyIsReserved() throws Exception {
        Long auctionId = createAuction();
        List<Long> bidderIds = new ArrayList<>();
        List<Runnable> bids = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            Long bidderId = createUserWithBalance("Bidder " + i);
            long amountCents = 20 + i;
            bidderIds.add(bidderId);
            bids.add(() -> auctionService.placeBid(auctionId, bidderId, amountCents, newRequestId()));
        }

        List<Throwable> failures = runAtTheSameTime(bids);

        // Lower bids that arrive after a higher one are rejected. No other failure is allowed.
        assertThat(failures).allSatisfy(failure -> assertThat(failure)
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("must be higher"));

        // The order is random, but the highest bid can never be rejected, so its bidder always wins.
        Long winnerId = bidderIds.getLast();
        Bid highestBid = findHighestBid(auctionId);
        assertThat(highestBid.getBidderId()).isEqualTo(winnerId);
        assertThat(highestBid.getAmountCents()).isEqualTo(29);

        for (Long bidderId : bidderIds) {
            long expectedReserve = bidderId.equals(winnerId) ? 29 : 0;
            assertBalances(bidderId, INITIAL_BALANCE - expectedReserve, expectedReserve);
        }
    }

    @Test
    void sameRequestSentConcurrentlyPlacesOneBid() throws Exception {
        Long auctionId = createAuction();
        Long aliceId = createUserWithBalance("Alice");
        String requestId = newRequestId();
        List<Runnable> bids = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            bids.add(() -> auctionService.placeBid(auctionId, aliceId, 50, requestId));
        }

        List<Throwable> failures = runAtTheSameTime(bids);

        // Every copy of the request must succeed, but only one of them places the bid.
        assertThat(failures).isEmpty();
        assertThat(countBids(auctionId)).isEqualTo(1);
        assertBalances(aliceId, INITIAL_BALANCE - 50, 50);
    }

    @Test
    void biddersOutbiddingEachOtherOnTwoAuctionsDoNotDeadlock() throws Exception {
        Long aliceId = createUserWithBalance("Alice");
        Long bobId = createUserWithBalance("Bob");

        for (int round = 0; round < 10; round++) {
            Long lampId = createAuction();
            Long clockId = createAuction();
            auctionService.placeBid(lampId, aliceId, 10, newRequestId());
            auctionService.placeBid(clockId, bobId, 10, newRequestId());

            // Bob's bid releases Alice's money and reserves his own. Alice's bid does the opposite.
            List<Throwable> failures = runAtTheSameTime(List.of(
                    () -> auctionService.placeBid(lampId, bobId, 20, newRequestId()),
                    () -> auctionService.placeBid(clockId, aliceId, 20, newRequestId())));

            assertThat(failures).isEmpty();
        }

        // Each of them is winning one auction per round with a bid of 20.
        assertBalances(aliceId, INITIAL_BALANCE - 200, 200);
        assertBalances(bobId, INITIAL_BALANCE - 200, 200);
    }

    /**
     * Runs all tasks at the same time and returns the exceptions they threw.
     */
    private List<Throwable> runAtTheSameTime(List<Runnable> tasks) throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<?>> results = new ArrayList<>();
            for (Runnable task : tasks) {
                results.add(executor.submit(() -> {
                    start.await();
                    task.run();
                    return null;
                }));
            }
            start.countDown();

            List<Throwable> failures = new ArrayList<>();
            for (Future<?> result : results) {
                try {
                    result.get();
                } catch (ExecutionException e) {
                    failures.add(e.getCause());
                }
            }
            return failures;
        } finally {
            executor.shutdownNow();
        }
    }

    private Long createAuction() {
        Long sellerId = userService.createUser("Seller").getId();
        Instant endTime = Instant.now().plus(1, ChronoUnit.HOURS);
        return auctionRepository.save(new Auction(sellerId, "Lamp", "Old brass lamp", 10, endTime)).getId();
    }

    private Long createUserWithBalance(String name) {
        Long userId = userService.createUser(name).getId();
        walletService.deposit(userId, INITIAL_BALANCE, newRequestId());
        return userId;
    }

    private String newRequestId() {
        return UUID.randomUUID().toString();
    }

    private Bid findHighestBid(Long auctionId) {
        Auction auction = auctionRepository.findById(auctionId).orElseThrow();
        return bidRepository.findById(auction.getHighestBidId()).orElseThrow();
    }

    private long countBids(Long auctionId) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM bids WHERE auction_id = ?", Long.class, auctionId);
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
