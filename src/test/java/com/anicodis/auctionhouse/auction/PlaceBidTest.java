package com.anicodis.auctionhouse.auction;

import com.anicodis.auctionhouse.TestcontainersConfiguration;
import com.anicodis.auctionhouse.common.ConflictException;
import com.anicodis.auctionhouse.user.UserService;
import com.anicodis.auctionhouse.wallet.InsufficientFundsException;
import com.anicodis.auctionhouse.wallet.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PlaceBidTest {

    private static final long STARTING_PRICE = 10;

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
    void firstBidAtStartingPriceBecomesHighestAndReservesMoney() {
        Long auctionId = createAuction();
        Long aliceId = createUserWithBalance("Alice", 100);

        auctionService.placeBid(auctionId, aliceId, STARTING_PRICE, newRequestId());

        assertHighestBid(auctionId, aliceId, STARTING_PRICE);
        assertBalances(aliceId, 90, 10);
    }

    @Test
    void firstBidBelowStartingPriceIsRejected() {
        Long auctionId = createAuction();
        Long aliceId = createUserWithBalance("Alice", 100);

        assertThatThrownBy(() -> auctionService.placeBid(auctionId, aliceId, STARTING_PRICE - 1, newRequestId()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("starting price");

        assertNoBids(auctionId);
        assertBalances(aliceId, 100, 0);
    }

    @Test
    void higherBidReleasesPreviousBiddersMoney() {
        Long auctionId = createAuction();
        Long aliceId = createUserWithBalance("Alice", 100);
        Long bobId = createUserWithBalance("Bob", 100);
        auctionService.placeBid(auctionId, aliceId, 50, newRequestId());

        auctionService.placeBid(auctionId, bobId, 60, newRequestId());

        assertHighestBid(auctionId, bobId, 60);
        assertBalances(aliceId, 100, 0);
        assertBalances(bobId, 40, 60);
    }

    @Test
    void equalBidIsRejected() {
        Long auctionId = createAuction();
        Long aliceId = createUserWithBalance("Alice", 100);
        Long bobId = createUserWithBalance("Bob", 100);
        auctionService.placeBid(auctionId, aliceId, 50, newRequestId());

        assertThatThrownBy(() -> auctionService.placeBid(auctionId, bobId, 50, newRequestId()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("higher");

        assertHighestBid(auctionId, aliceId, 50);
        assertBalances(aliceId, 50, 50);
        assertBalances(bobId, 100, 0);
    }

    @Test
    void bidderCanRaiseOwnBidUsingMoneyAlreadyReserved() {
        Long auctionId = createAuction();
        Long aliceId = createUserWithBalance("Alice", 100);
        auctionService.placeBid(auctionId, aliceId, 80, newRequestId());

        // Only 20 is free, so this works only if the 80 is released first.
        auctionService.placeBid(auctionId, aliceId, 90, newRequestId());

        assertHighestBid(auctionId, aliceId, 90);
        assertBalances(aliceId, 10, 90);
    }

    @Test
    void bidWithoutEnoughMoneyLeavesPreviousBidderWinning() {
        Long auctionId = createAuction();
        Long aliceId = createUserWithBalance("Alice", 100);
        Long bobId = createUserWithBalance("Bob", 55);
        auctionService.placeBid(auctionId, aliceId, 50, newRequestId());

        assertThatThrownBy(() -> auctionService.placeBid(auctionId, bobId, 60, newRequestId()))
                .isInstanceOf(InsufficientFundsException.class);

        // Alice's money was released before Bob's reserve failed, so the release must roll back too.
        assertHighestBid(auctionId, aliceId, 50);
        assertBalances(aliceId, 50, 50);
        assertBalances(bobId, 55, 0);
    }

    @Test
    void sellerCannotBidOnOwnAuction() {
        Long sellerId = createUserWithBalance("Seller", 100);
        Long auctionId = createAuction(sellerId);

        assertThatThrownBy(() -> auctionService.placeBid(auctionId, sellerId, 50, newRequestId()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Seller");

        assertNoBids(auctionId);
        assertBalances(sellerId, 100, 0);
    }

    @Test
    void closedAuctionRejectsBids() {
        Long auctionId = createAuction();
        Long aliceId = createUserWithBalance("Alice", 100);
        closeAuction(auctionId);

        assertThatThrownBy(() -> auctionService.placeBid(auctionId, aliceId, 50, newRequestId()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("closed");

        assertNoBids(auctionId);
        assertBalances(aliceId, 100, 0);
    }

    @Test
    void repeatedRequestPlacesBidOnlyOnce() {
        Long auctionId = createAuction();
        Long aliceId = createUserWithBalance("Alice", 100);
        String requestId = newRequestId();

        auctionService.placeBid(auctionId, aliceId, 50, requestId);
        auctionService.placeBid(auctionId, aliceId, 50, requestId);

        assertThat(countBids(auctionId)).isEqualTo(1);
        assertBalances(aliceId, 50, 50);
    }

    @Test
    void repeatedRequestStillSucceedsAfterAuctionCloses() {
        Long auctionId = createAuction();
        Long aliceId = createUserWithBalance("Alice", 100);
        String requestId = newRequestId();
        auctionService.placeBid(auctionId, aliceId, 50, requestId);
        closeAuction(auctionId);

        auctionService.placeBid(auctionId, aliceId, 50, requestId);

        assertHighestBid(auctionId, aliceId, 50);
        assertBalances(aliceId, 50, 50);
    }

    @Test
    void sameRequestIdForDifferentBidIsRejected() {
        Long auctionId = createAuction();
        Long aliceId = createUserWithBalance("Alice", 100);
        String requestId = newRequestId();
        auctionService.placeBid(auctionId, aliceId, 50, requestId);

        assertThatThrownBy(() -> auctionService.placeBid(auctionId, aliceId, 60, requestId))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already used");

        assertHighestBid(auctionId, aliceId, 50);
        assertBalances(aliceId, 50, 50);
    }

    private Long createAuction() {
        return createAuction(userService.createUser("Seller").getId());
    }

    private Long createAuction(Long sellerId) {
        Instant endTime = Instant.now().plus(1, ChronoUnit.HOURS);
        return auctionRepository.save(new Auction(sellerId, "Lamp", "Old brass lamp", STARTING_PRICE, endTime)).getId();
    }

    private void closeAuction(Long auctionId) {
        Auction auction = auctionRepository.findById(auctionId).orElseThrow();
        auction.close();
        // No transaction is open in the test, so the change must be saved explicitly.
        auctionRepository.save(auction);
    }

    private Long createUserWithBalance(String name, long amountCents) {
        Long userId = userService.createUser(name).getId();
        walletService.deposit(userId, amountCents, newRequestId());
        return userId;
    }

    private String newRequestId() {
        return UUID.randomUUID().toString();
    }

    private void assertHighestBid(Long auctionId, Long expectedBidderId, long expectedAmount) {
        Auction auction = auctionRepository.findById(auctionId).orElseThrow();
        Bid highestBid = bidRepository.findById(auction.getHighestBidId()).orElseThrow();
        assertThat(highestBid.getBidderId()).isEqualTo(expectedBidderId);
        assertThat(highestBid.getAmountCents()).isEqualTo(expectedAmount);
    }

    private void assertNoBids(Long auctionId) {
        assertThat(countBids(auctionId)).isZero();
        assertThat(auctionRepository.findById(auctionId).orElseThrow().getHighestBidId()).isNull();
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
