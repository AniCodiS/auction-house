CREATE TABLE credentials
(
    user_id       BIGINT PRIMARY KEY,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT credentials_unique_email UNIQUE (email),
    CONSTRAINT credentials_email_lowercase CHECK (email = lower(email))
);
