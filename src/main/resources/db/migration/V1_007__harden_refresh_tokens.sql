-- V1_007: Store refresh tokens as SHA-256 digests and track rotation
-- A leaked table or backup must not contain usable credentials. Existing tokens are
-- digested in place, so active sessions stay valid.
UPDATE refresh_tokens SET token = encode(sha256(convert_to(token, 'UTF8')), 'hex');

ALTER TABLE refresh_tokens RENAME COLUMN token TO token_hash;
ALTER TABLE refresh_tokens ALTER COLUMN token_hash TYPE VARCHAR(64);
ALTER TABLE refresh_tokens RENAME CONSTRAINT uq_refresh_tokens_token TO uq_refresh_tokens_token_hash;

-- Distinguishes "replaced by a refresh" from "ended by login/logout". Presenting a
-- rotated token again means it was copied.
ALTER TABLE refresh_tokens ADD COLUMN rotated BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN refresh_tokens.token_hash IS 'Hex SHA-256 digest of the refresh token. The token itself is never stored.';
COMMENT ON COLUMN refresh_tokens.rotated    IS 'TRUE when revoked because it was exchanged for a new token.';

-- Redundant: the unique constraint already provides this index
DROP INDEX idx_refresh_tokens_token;

-- The cleanup job deletes by expiry regardless of revocation state
DROP INDEX idx_refresh_tokens_expires_at;
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens (expires_at);
