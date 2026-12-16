-- V1_008: Let a soft-deleted user's email be registered again
-- The table-wide constraint contradicted idx_users_email_active, which already
-- guarantees uniqueness among active users.
ALTER TABLE users DROP CONSTRAINT uq_users_email;
