CREATE TABLE credentials (
    user_id BIGINT PRIMARY KEY,
    password_hash VARCHAR(100) NOT NULL,

    CONSTRAINT fk_credentials_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE CASCADE
);