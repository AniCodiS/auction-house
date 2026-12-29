CREATE TABLE users
(
    id   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL
);

CREATE TABLE accounts
(
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id       BIGINT,
    balance_cents BIGINT      NOT NULL DEFAULT 0,
    type          VARCHAR(50) NOT NULL,
    FOREIGN KEY (user_id) REFERENCES users (id),
    UNIQUE NULLS NOT DISTINCT (user_id, type),
    CONSTRAINT accounts_type_valid CHECK (type IN ('MAIN', 'RESERVE', 'EXTERNAL')),
    CONSTRAINT accounts_owner_valid CHECK (
        (type = 'EXTERNAL' AND user_id IS NULL)
            OR
        (type <> 'EXTERNAL' AND user_id IS NOT NULL)
        ),
    CONSTRAINT accounts_balance_not_negative CHECK (type = 'EXTERNAL' OR balance_cents >= 0)
);

CREATE TABLE transfers
(
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    from_account_id BIGINT       NOT NULL,
    to_account_id   BIGINT       NOT NULL,
    amount_cents    BIGINT       NOT NULL CHECK (amount_cents > 0),
    type            VARCHAR(50)  NOT NULL,
    request_id      VARCHAR(100) NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    FOREIGN KEY (from_account_id) REFERENCES accounts (id),
    FOREIGN KEY (to_account_id) REFERENCES accounts (id),
    UNIQUE (request_id, type),
    CONSTRAINT transfers_type_valid CHECK (type IN ('DEPOSIT', 'RESERVE', 'RELEASE', 'PAY')),
    CONSTRAINT transfers_accounts_valid CHECK (
        from_account_id != to_account_id
        )
);

INSERT INTO accounts (user_id, balance_cents, type)
VALUES (NULL, 0, 'EXTERNAL');