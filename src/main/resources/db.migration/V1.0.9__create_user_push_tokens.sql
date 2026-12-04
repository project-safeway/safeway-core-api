CREATE TABLE user_push_tokens (
    id CHAR(36) PRIMARY KEY,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    deleted_at DATETIME NULL,
    user_id CHAR(36) NOT NULL,
    token VARCHAR(255) NOT NULL,
    platform VARCHAR(20) NULL,
    CONSTRAINT uk_user_push_tokens_token UNIQUE (token),
    CONSTRAINT fk_user_push_tokens_user FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE INDEX idx_user_push_tokens_user_active
    ON user_push_tokens (user_id, active);
