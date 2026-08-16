-- V1_004: Create refresh_tokens table for token rotation and revocation
-- Token rotation: every refresh invalidates the old token and issues a new one.
-- Revoked/expired tokens are purged by a scheduled job (see TokenCleanupScheduler).
CREATE TABLE refresh_tokens (
    id              BIGINT                      NOT NULL GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- JWT tokens can be long; 512 covers standard HMAC-SHA256 JWTs with room to spare
    token           VARCHAR(512)                NOT NULL,
    user_id         BIGINT                      NOT NULL,
    expires_at      TIMESTAMP WITH TIME ZONE    NOT NULL,
    revoked         BOOLEAN                     NOT NULL DEFAULT FALSE,
    revoked_at      TIMESTAMP WITH TIME ZONE,
    created_by          VARCHAR(100),
    created_date_time   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT clock_timestamp(),
    updated_by          VARCHAR(100),
    updated_date_time   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT clock_timestamp(),

    CONSTRAINT uq_refresh_tokens_token      UNIQUE (token),
    CONSTRAINT fk_refresh_tokens_user       FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT chk_refresh_tokens_revoked   CHECK (
        (revoked = FALSE AND revoked_at IS NULL) OR
        (revoked = TRUE  AND revoked_at IS NOT NULL)
    )
);

COMMENT ON TABLE  refresh_tokens            IS 'Persisted refresh tokens supporting rotation and explicit revocation.';
COMMENT ON COLUMN refresh_tokens.revoked_at IS 'Timestamp when the token was revoked. NULL if still valid.';
COMMENT ON COLUMN refresh_tokens.token      IS 'The signed JWT string. Treat as a secret at rest.';

-- Primary lookup: validate an incoming refresh token
CREATE INDEX idx_refresh_tokens_token      ON refresh_tokens (token);
-- Revoke all tokens for a user on logout
CREATE INDEX idx_refresh_tokens_user_id    ON refresh_tokens (user_id);
-- Cleanup job: find and delete expired/revoked tokens efficiently
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens (expires_at)
    WHERE revoked = FALSE;
