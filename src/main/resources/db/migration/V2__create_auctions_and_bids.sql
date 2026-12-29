CREATE TABLE auctions
(
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    seller_id            BIGINT       NOT NULL,
    title                VARCHAR(255) NOT NULL,
    description          TEXT,
    starting_price_cents BIGINT       NOT NULL,
    highest_bid_id       BIGINT,
    state                VARCHAR(50)  NOT NULL,
    end_time             TIMESTAMPTZ  NOT NULL,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (seller_id) REFERENCES users (id),
    CONSTRAINT starting_price_positive CHECK (starting_price_cents > 0),
    CONSTRAINT auctions_state_valid CHECK (state IN ('ACTIVE', 'CLOSED')),
    CONSTRAINT auctions_end_time_after_created_at CHECK (end_time > created_at)
);

CREATE TABLE bids
(
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    auction_id   BIGINT       NOT NULL,
    bidder_id    BIGINT       NOT NULL,
    amount_cents BIGINT       NOT NULL,
    request_id   VARCHAR(100) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    FOREIGN KEY (auction_id) REFERENCES auctions (id),
    FOREIGN KEY (bidder_id) REFERENCES users (id),
    CONSTRAINT no_duplicate_bid UNIQUE (auction_id, amount_cents),
    CONSTRAINT bids_amount_positive CHECK (amount_cents > 0),
    CONSTRAINT bids_unique_request_id UNIQUE (request_id)
);

ALTER TABLE auctions
    ADD CONSTRAINT auctions_highest_bid_fk FOREIGN KEY (highest_bid_id) REFERENCES bids (id);