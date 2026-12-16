-- V1_009: Record requests with non-standard HTTP methods
-- Such requests are rejected by the gateway but are exactly what an audit trail should show.
ALTER TABLE audit_logs DROP CONSTRAINT chk_audit_logs_method;
