-- =============================================================
-- Identity Service — Initial Schema
-- Tables: users, auth, role, permission, role_permission, auth_role
-- =============================================================

-- 1. users
CREATE TABLE IF NOT EXISTS users (
    user_id     VARCHAR(36)  PRIMARY KEY DEFAULT gen_random_uuid()::VARCHAR,
    email       VARCHAR(255) NOT NULL UNIQUE,
    username    VARCHAR(100) NOT NULL,
    status      VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    version     BIGINT       NOT NULL DEFAULT 0,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    deleted_at  TIMESTAMP WITH TIME ZONE
);

CREATE INDEX IF NOT EXISTS idx_users_email    ON users (email)    WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_users_status   ON users (status)   WHERE deleted_at IS NULL;

-- 2. auth
CREATE TABLE IF NOT EXISTS auth (
    auth_id         VARCHAR(36)  PRIMARY KEY DEFAULT gen_random_uuid()::VARCHAR,
    user_id         VARCHAR(36)  NOT NULL REFERENCES users (user_id),
    provider        VARCHAR(50)  NOT NULL DEFAULT 'LOCAL',
    provider_id     VARCHAR(255),
    password_hash   VARCHAR(255),
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    deleted_at      TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_auth_user_provider UNIQUE (user_id, provider)
);

CREATE INDEX IF NOT EXISTS idx_auth_user_id     ON auth (user_id);
CREATE INDEX IF NOT EXISTS idx_auth_provider_id ON auth (provider, provider_id) WHERE deleted_at IS NULL;

-- 3. role
CREATE TABLE IF NOT EXISTS role (
    role_id     VARCHAR(36)  PRIMARY KEY DEFAULT gen_random_uuid()::VARCHAR,
    name        VARCHAR(100) NOT NULL UNIQUE,
    description VARCHAR(500),
    is_system   BOOLEAN      NOT NULL DEFAULT FALSE,
    version     BIGINT       NOT NULL DEFAULT 0,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    deleted_at  TIMESTAMP WITH TIME ZONE
);

CREATE INDEX IF NOT EXISTS idx_role_name ON role (name) WHERE deleted_at IS NULL;

-- 4. permission
CREATE TABLE IF NOT EXISTS permission (
    permission_id   VARCHAR(36)  PRIMARY KEY DEFAULT gen_random_uuid()::VARCHAR,
    name            VARCHAR(100) NOT NULL UNIQUE,
    description     VARCHAR(500),
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    deleted_at      TIMESTAMP WITH TIME ZONE
);

CREATE INDEX IF NOT EXISTS idx_permission_name ON permission (name) WHERE deleted_at IS NULL;

-- 5. role_permission (join table)
CREATE TABLE IF NOT EXISTS role_permission (
    role_id         VARCHAR(36) NOT NULL REFERENCES role (role_id),
    permission_id   VARCHAR(36) NOT NULL REFERENCES permission (permission_id),
    granted_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    version         BIGINT NOT NULL DEFAULT 0,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    PRIMARY KEY (role_id, permission_id)
);

CREATE INDEX IF NOT EXISTS idx_role_permission_role_id       ON role_permission (role_id);
CREATE INDEX IF NOT EXISTS idx_role_permission_permission_id ON role_permission (permission_id);

-- 6. auth_role (join table — links auth session/credential to a role)
CREATE TABLE IF NOT EXISTS auth_role (
    auth_id     VARCHAR(36) NOT NULL REFERENCES auth (auth_id),
    role_id     VARCHAR(36) NOT NULL REFERENCES role (role_id),
    assigned_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    version     BIGINT NOT NULL DEFAULT 0,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    PRIMARY KEY (auth_id, role_id)
);

CREATE INDEX IF NOT EXISTS idx_auth_role_auth_id ON auth_role (auth_id);
CREATE INDEX IF NOT EXISTS idx_auth_role_role_id ON auth_role (role_id);

-- =============================================================
-- Seed: system roles (is_system=true, must never be deleted)
-- =============================================================
INSERT INTO role (role_id, name, description, is_system)
VALUES
    ('00000000-0000-0000-0000-000000000001', 'ADMIN', 'System administrator with full access', TRUE),
    ('00000000-0000-0000-0000-000000000002', 'USER',  'Default role for all registered users', TRUE)
ON CONFLICT (name) DO NOTHING;

-- =============================================================
-- Seed: base permissions (resource:action format)
-- =============================================================
INSERT INTO permission (permission_id, name, description)
VALUES
    ('10000000-0000-0000-0000-000000000001', 'user:read_profile',    'Read own profile'),
    ('10000000-0000-0000-0000-000000000002', 'user:update_profile',  'Update own profile'),
    ('10000000-0000-0000-0000-000000000003', 'user:change_password', 'Change own password'),
    ('10000000-0000-0000-0000-000000000004', 'interview:create',     'Create an interview'),
    ('10000000-0000-0000-0000-000000000005', 'interview:read',       'Read interviews'),
    ('10000000-0000-0000-0000-000000000006', 'admin:list_users',     'List all users'),
    ('10000000-0000-0000-0000-000000000007', 'admin:update_user',    'Update any user'),
    ('10000000-0000-0000-0000-000000000008', 'admin:manage_roles',   'Manage roles and permissions')
ON CONFLICT (name) DO NOTHING;

-- Assign all permissions to ADMIN
INSERT INTO role_permission (role_id, permission_id)
SELECT '00000000-0000-0000-0000-000000000001', permission_id
FROM permission
ON CONFLICT DO NOTHING;

-- Assign user-scoped permissions to USER role
INSERT INTO role_permission (role_id, permission_id)
SELECT '00000000-0000-0000-0000-000000000002', permission_id
FROM permission
WHERE name IN ('user:read_profile', 'user:update_profile', 'user:change_password', 'interview:create', 'interview:read')
ON CONFLICT DO NOTHING;
