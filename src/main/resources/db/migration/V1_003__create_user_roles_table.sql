-- V1_003: Create user_roles join table
-- Composite PK on (user_id, role_id) prevents duplicate assignments at the DB level.
-- ON DELETE CASCADE preserves referential integrity when a user or role is removed.
CREATE TABLE user_roles (
    user_id     BIGINT  NOT NULL,
    role_id     BIGINT  NOT NULL,
    assigned_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT clock_timestamp(),
    assigned_by VARCHAR(100),

    CONSTRAINT pk_user_roles        PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_roles_user   FOREIGN KEY (user_id) REFERENCES users(id)  ON DELETE CASCADE,
    CONSTRAINT fk_user_roles_role   FOREIGN KEY (role_id) REFERENCES roles(id)  ON DELETE RESTRICT
);

-- fk_user_roles_role uses RESTRICT: prevents accidental deletion of a role that
-- is still assigned to users. Drop all assignments first.

COMMENT ON TABLE  user_roles             IS 'Many-to-many mapping between users and roles.';
COMMENT ON COLUMN user_roles.assigned_at IS 'When the role was granted to the user.';
COMMENT ON COLUMN user_roles.assigned_by IS 'Admin or system that granted the role.';

-- The primary key index already covers user_id lookups.
-- An explicit index on role_id speeds up "who has this role?" queries.
CREATE INDEX idx_user_roles_role_id ON user_roles (role_id);
