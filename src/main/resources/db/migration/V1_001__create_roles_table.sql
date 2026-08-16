-- V1_001: Create roles lookup table
-- Role names use the ROLE_ prefix required by Spring Security's authority model.
CREATE TABLE roles (
    id                  BIGINT                      NOT NULL GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                VARCHAR(50)                 NOT NULL,
    description         VARCHAR(255),
    created_by          VARCHAR(100),
    created_date_time   TIMESTAMP WITH TIME ZONE    NOT NULL DEFAULT clock_timestamp(),
    updated_by          VARCHAR(100),
    updated_date_time   TIMESTAMP WITH TIME ZONE    NOT NULL DEFAULT clock_timestamp(),

    CONSTRAINT uq_roles_name UNIQUE (name),
    CONSTRAINT chk_roles_name_prefix CHECK (name LIKE 'ROLE_%')
);

COMMENT ON TABLE  roles               IS 'Application roles assigned to users for authorization.';
COMMENT ON COLUMN roles.name          IS 'Spring Security authority name. Must start with ROLE_.';

-- Seed default roles
INSERT INTO roles (name, description) VALUES
    ('ROLE_ADMIN',  'Administrator with full system access'),
    ('ROLE_USER',   'Standard authenticated user'),
    ('ROLE_VIEWER', 'Read-only access to permitted resources');
