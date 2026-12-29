package com.anicodis.auctionhouse;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ApiTest {

    private static final String PASSWORD = "correct horse";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void userCanDepositAndBid() throws Exception {
        String sellerToken = registerAndLogin();
        String aliceToken = registerAndLogin();
        String bobToken = registerAndLogin();
        deposit(aliceToken, 100, newRequestId()).andExpect(jsonPath("$.availableCents").value(100));
        deposit(bobToken, 100, newRequestId());
        long auctionId = createAuction(sellerToken);

        placeBid(aliceToken, auctionId, 50, newRequestId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.highestBidCents").value(50));
        placeBid(bobToken, auctionId, 60, newRequestId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.highestBidCents").value(60));

        assertWallet(aliceToken, 100, 0);
        assertWallet(bobToken, 40, 60);
        // Anyone can look at an auction without logging in.
        mockMvc.perform(get("/api/auctions/{id}", auctionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Lamp"))
                .andExpect(jsonPath("$.state").value("ACTIVE"))
                .andExpect(jsonPath("$.highestBidCents").value(60));
    }

    @Test
    void anyoneCanListActiveAuctions() throws Exception {
        String sellerToken = registerAndLogin();
        createAuction(sellerToken);

        mockMvc.perform(get("/api/auctions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").isNumber())
                .andExpect(jsonPath("$[0].state").value("ACTIVE"));
        mockMvc.perform(get("/api/auctions").param("lastEndTime", "9000-01-01T00:00:00Z").param("lastId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(get("/api/auctions").param("lastEndTime", "yesterday"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void requestsWithoutValidTokenAreRejected() throws Exception {
        mockMvc.perform(get("/api/wallet")).andExpect(status().isUnauthorized());
        mockMvc.perform(authorized(get("/api/wallet"), "not-a-token")).andExpect(status().isUnauthorized());
        mockMvc.perform(json(post("/api/auctions"), "{}")).andExpect(status().isUnauthorized());
        mockMvc.perform(json(post("/api/auctions/1/bids"), "{\"amountCents\": 50}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void emailCanBeRegisteredOnlyOnce() throws Exception {
        String email = newEmail();
        register(email, PASSWORD).andExpect(status().isCreated());

        register(email.toUpperCase(), PASSWORD)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Email is already registered"));
    }

    @Test
    void wrongPasswordAndUnknownEmailGetTheSameAnswer() throws Exception {
        String email = newEmail();
        register(email, PASSWORD);

        login(email, "wrong password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Wrong email or password"));
        login(newEmail(), PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Wrong email or password"));
    }

    @Test
    void invalidRegistrationSaysWhichFieldsAreWrong() throws Exception {
        register("not-an-email", "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasItem(containsString("email"))))
                .andExpect(jsonPath("$.errors", hasItem(containsString("password"))));
        register(newEmail(), "ü".repeat(37))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasItem(containsString("72 bytes"))));
    }

    @Test
    void invalidAmountsAndMissingRequestIdAreRejected() throws Exception {
        String token = registerAndLogin();

        deposit(token, -5, newRequestId())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasItem(containsString("amountCents"))));
        deposit(token, 5, "x".repeat(101)).andExpect(status().isBadRequest());
        mockMvc.perform(authorized(json(post("/api/wallet/deposits"), "{\"amountCents\": 5}"), token))
                .andExpect(status().isBadRequest());

        assertWallet(token, 0, 0);
    }

    @Test
    void repeatedDepositIsCountedOnce() throws Exception {
        String token = registerAndLogin();
        String requestId = newRequestId();

        deposit(token, 100, requestId).andExpect(status().isOk());
        deposit(token, 100, requestId).andExpect(status().isOk());

        assertWallet(token, 100, 0);
    }

    @Test
    void rejectedBidsExplainWhy() throws Exception {
        String sellerToken = registerAndLogin();
        String aliceToken = registerAndLogin();
        deposit(aliceToken, 30, newRequestId());
        long auctionId = createAuction(sellerToken);

        placeBid(aliceToken, auctionId, 5, newRequestId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("starting price")));
        placeBid(aliceToken, auctionId, 50, newRequestId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("Insufficient balance")));
        placeBid(sellerToken, auctionId, 50, newRequestId())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("Seller")));
        placeBid(aliceToken, Long.MAX_VALUE, 50, newRequestId()).andExpect(status().isNotFound());

        assertWallet(aliceToken, 30, 0);
    }

    private String registerAndLogin() throws Exception {
        String email = newEmail();
        register(email, PASSWORD).andExpect(status().isCreated());
        String response = login(email, PASSWORD)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private ResultActions register(String email, String password) throws Exception {
        return mockMvc.perform(json(post("/api/register"), """
                {"name": "Test user", "email": "%s", "password": "%s"}""".formatted(email, password)));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(json(post("/api/login"), """
                {"email": "%s", "password": "%s"}""".formatted(email, password)));
    }

    private ResultActions deposit(String token, long amountCents, String requestId) throws Exception {
        return mockMvc.perform(authorized(json(post("/api/wallet/deposits"), """
                {"amountCents": %d}""".formatted(amountCents)), token)
                .header("Idempotency-Key", requestId));
    }

    private ResultActions placeBid(String token, long auctionId, long amountCents, String requestId) throws Exception {
        return mockMvc.perform(authorized(json(post("/api/auctions/{id}/bids", auctionId), """
                {"amountCents": %d}""".formatted(amountCents)), token)
                .header("Idempotency-Key", requestId));
    }

    private long createAuction(String token) throws Exception {
        String response = mockMvc.perform(authorized(json(post("/api/auctions"), """
                        {"title": "Lamp", "description": "Old brass lamp", "startingPriceCents": 10, "endTime": "%s"}"""
                        .formatted(Instant.now().plus(1, ChronoUnit.HOURS))), token))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(response, "$.id").longValue();
    }

    private void assertWallet(String token, long availableCents, long reservedCents) throws Exception {
        mockMvc.perform(authorized(get("/api/wallet"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableCents").value(availableCents))
                .andExpect(jsonPath("$.reservedCents").value(reservedCents));
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token);
    }

    private String newEmail() {
        return UUID.randomUUID() + "@example.com";
    }

    private String newRequestId() {
        return UUID.randomUUID().toString();
    }
}
