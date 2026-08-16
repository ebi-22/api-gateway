-- V1_006: Create audit_logs table for centralized request/response logging
-- This table is append-only and grows continuously.
-- PRODUCTION NOTE: Partition by range on created_date_time (monthly) once row count
-- exceeds ~10M rows. Archive partitions older than your retention policy (e.g. 90 days).
CREATE TABLE audit_logs (
    id                  BIGINT                      NOT NULL GENERATED ALWAYS AS IDENTITY,
    request_id          VARCHAR(100),
    user_email          VARCHAR(255),
    method              VARCHAR(10)                 NOT NULL,
    uri                 VARCHAR(1000)               NOT NULL,
    status_code         SMALLINT,
    client_ip           VARCHAR(45),    -- 45 chars covers full IPv6 addresses
    duration_ms         INTEGER,        -- INT is sufficient; requests over 2B ms would be a bug
    created_date_time   TIMESTAMP WITH TIME ZONE    NOT NULL DEFAULT clock_timestamp(),

    CONSTRAINT pk_audit_logs PRIMARY KEY (id),
    CONSTRAINT chk_audit_logs_method CHECK (
        method IN ('GET','POST','PUT','PATCH','DELETE','HEAD','OPTIONS','TRACE','CONNECT')
    ),
    CONSTRAINT chk_audit_logs_status CHECK (status_code BETWEEN 100 AND 599),
    CONSTRAINT chk_audit_logs_duration CHECK (duration_ms >= 0)
);

COMMENT ON TABLE  audit_logs               IS 'Immutable HTTP request audit trail. Never update or delete rows; archive old partitions instead.';
COMMENT ON COLUMN audit_logs.client_ip     IS 'Client IP (IPv4 or IPv6). 45 chars covers full IPv6 notation.';
COMMENT ON COLUMN audit_logs.duration_ms   IS 'End-to-end request duration in milliseconds measured at the gateway.';

-- High-cardinality lookups (admin search by user)
CREATE INDEX idx_audit_logs_user_email   ON audit_logs (user_email, created_date_time DESC)
    WHERE user_email IS NOT NULL;

-- Time-range queries (most common access pattern)
CREATE INDEX idx_audit_logs_created_date ON audit_logs (created_date_time DESC);

-- Error investigation (filter 4xx/5xx)
CREATE INDEX idx_audit_logs_status_code  ON audit_logs (status_code, created_date_time DESC)
    WHERE status_code >= 400;

-- Request tracing by correlation ID
CREATE INDEX idx_audit_logs_request_id   ON audit_logs (request_id)
    WHERE request_id IS NOT NULL;
