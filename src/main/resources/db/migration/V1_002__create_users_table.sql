-- V1_002: Create users table
CREATE TABLE users (
    id                  BIGINT                      NOT NULL GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email               VARCHAR(255)                NOT NULL,
    -- BCrypt hash is always 60 chars; 72 gives headroom for future algorithm migration
    password_hash       VARCHAR(72)                 NOT NULL,
    first_name          VARCHAR(100)                NOT NULL,
    last_name           VARCHAR(100)                NOT NULL,
    enabled             BOOLEAN                     NOT NULL DEFAULT TRUE,
    account_locked      BOOLEAN                     NOT NULL DEFAULT FALSE,
    -- Soft delete: NULL means active; set to clock_timestamp() on logical deletion
    deleted_at          TIMESTAMP WITH TIME ZONE,
    created_by          VARCHAR(100),
    created_date_time   TIMESTAMP WITH TIME ZONE    NOT NULL DEFAULT clock_timestamp(),
    updated_by          VARCHAR(100),
    updated_date_time   TIMESTAMP WITH TIME ZONE    NOT NULL DEFAULT clock_timestamp(),

    CONSTRAINT uq_users_email           UNIQUE (email),
    CONSTRAINT chk_users_email_format   CHECK (email ~* '^[^@\s]+@[^@\s]+\.[^@\s]+$'),
    CONSTRAINT chk_users_first_name_len CHECK (char_length(first_name) >= 2),
    CONSTRAINT chk_users_last_name_len  CHECK (char_length(last_name)  >= 2)
);

COMMENT ON TABLE  users              IS 'Registered user accounts.';
COMMENT ON COLUMN users.deleted_at   IS 'Soft-delete timestamp. NULL = active. Never hard-delete users to preserve audit trail.';
COMMENT ON COLUMN users.password_hash IS 'BCrypt-hashed password. Never store plaintext.';

-- Partial index: only active (non-deleted) users need fast email lookup for auth
CREATE UNIQUE INDEX idx_users_email_active
    ON users (email)
    WHERE deleted_at IS NULL;

-- General index for admin lookups including deleted users
CREATE INDEX idx_users_created_date ON users (created_date_time DESC);
