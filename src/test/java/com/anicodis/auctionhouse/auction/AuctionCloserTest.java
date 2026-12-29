package com.anicodis.auctionhouse.auction;

import com.anicodis.auctionhouse.TestcontainersConfiguration;
import com.anicodis.auctionhouse.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class AuctionCloserTest {

    @Autowired
    private UserService userService;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void schedulerClosesOnlyEndedAuctions() {
        Long runningId = createAuction();
        Long endedId = createAuction();
        endAuction(endedId);

        // Nothing calls the closer here: the scheduler has to do it on its own.
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(findState(endedId)).isEqualTo(AuctionState.CLOSED));

        assertThat(findState(runningId)).isEqualTo(AuctionState.ACTIVE);
    }

    private Long createAuction() {
        Long sellerId = userService.createUser("Seller").getId();
        Instant endTime = Instant.now().plus(1, ChronoUnit.HOURS);
        return auctionRepository.save(new Auction(sellerId, "Lamp", "Old brass lamp", 10, endTime)).getId();
    }

    private void endAuction(Long auctionId) {
        jdbcTemplate.update(
                "UPDATE auctions SET end_time = created_at + INTERVAL '1 millisecond' WHERE id = ?", auctionId);
    }

    private AuctionState findState(Long auctionId) {
        return auctionRepository.findById(auctionId).orElseThrow().getState();
    }
}
