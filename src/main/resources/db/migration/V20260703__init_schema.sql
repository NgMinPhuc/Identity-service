-- =============================================================
-- V20260703__init_schema.sql
-- Initial schema for identity_service_db (all 6 tables + seed)
-- =============================================================

-- 1. auth ---------------------------------------------------------
CREATE TABLE IF NOT EXISTS auth (
    auth_id         UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    provider        VARCHAR(50)  NOT NULL DEFAULT 'LOCAL',
    provider_id     VARCHAR(100),
    password_hash   VARCHAR(255),
    email           VARCHAR(100),
    email_verified  BOOLEAN      NOT NULL DEFAULT FALSE,
    last_login_at   TIMESTAMP WITH TIME ZONE,
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    deleted_at      TIMESTAMP WITH TIME ZONE
);

CREATE INDEX        IF NOT EXISTS idx_auth_provider_id ON auth (provider, provider_id) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS idx_auth_email       ON auth (email)                 WHERE deleted_at IS NULL;

-- 2. role ---------------------------------------------------------
CREATE TABLE IF NOT EXISTS role (
    role_id     UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(50)  NOT NULL UNIQUE,
    description VARCHAR(500),
    is_system   BOOLEAN      NOT NULL DEFAULT FALSE,
    version     BIGINT       NOT NULL DEFAULT 0,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    deleted_at  TIMESTAMP WITH TIME ZONE
);

CREATE INDEX IF NOT EXISTS idx_role_name ON role (name) WHERE deleted_at IS NULL;

-- 3. permission ---------------------------------------------------
CREATE TABLE IF NOT EXISTS permission (
    permission_id   UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    name            VARCHAR(50)  NOT NULL UNIQUE,
    description     VARCHAR(500),
    resource        VARCHAR(100),
    action          VARCHAR(100),
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    deleted_at      TIMESTAMP WITH TIME ZONE
);

CREATE INDEX IF NOT EXISTS idx_permission_name ON permission (name) WHERE deleted_at IS NULL;

-- 4. users --------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    user_id     UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    auth_id     UUID         NOT NULL REFERENCES auth (auth_id),
    email       VARCHAR(100) NOT NULL UNIQUE,
    username    VARCHAR(50)  NOT NULL,
    full_name   VARCHAR(255),
    avatar_url  VARCHAR(500),
    bio         TEXT,
    status      VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    role        VARCHAR(50),
    version     BIGINT       NOT NULL DEFAULT 0,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    deleted_at  TIMESTAMP WITH TIME ZONE
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_users_auth_id ON users (auth_id);
CREATE UNIQUE INDEX IF NOT EXISTS idx_users_username ON users (username) WHERE deleted_at IS NULL;
CREATE INDEX        IF NOT EXISTS idx_users_email   ON users (email)  WHERE deleted_at IS NULL;
CREATE INDEX        IF NOT EXISTS idx_users_status  ON users (status) WHERE deleted_at IS NULL;

-- 5. role_permission (M:N join) -----------------------------------
CREATE TABLE IF NOT EXISTS role_permission (
    role_id         UUID NOT NULL REFERENCES role (role_id),
    permission_id   UUID NOT NULL REFERENCES permission (permission_id),
    granted_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    version         BIGINT NOT NULL DEFAULT 0,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    PRIMARY KEY (role_id, permission_id)
);

CREATE INDEX IF NOT EXISTS idx_role_permission_role_id       ON role_permission (role_id);
CREATE INDEX IF NOT EXISTS idx_role_permission_permission_id ON role_permission (permission_id);

-- 6. auth_role (M:N join) -----------------------------------------
CREATE TABLE IF NOT EXISTS auth_role (
    auth_id     UUID NOT NULL REFERENCES auth (auth_id),
    role_id     UUID NOT NULL REFERENCES role (role_id),
    assigned_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    version     BIGINT NOT NULL DEFAULT 0,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    PRIMARY KEY (auth_id, role_id)
);

CREATE INDEX IF NOT EXISTS idx_auth_role_auth_id ON auth_role (auth_id);
CREATE INDEX IF NOT EXISTS idx_auth_role_role_id ON auth_role (role_id);

-- =============================================================
-- Seed data
-- =============================================================

INSERT INTO role (role_id, name, description, is_system)
VALUES
    ('00000000-0000-0000-0000-000000000001', 'ADMIN', 'System administrator with full access', TRUE),
    ('00000000-0000-0000-0000-000000000002', 'USER',  'Default role for all registered users', TRUE)
ON CONFLICT (name) DO NOTHING;

INSERT INTO permission (permission_id, name, description, resource, action)
VALUES
    ('10000000-0000-0000-0000-000000000001', 'user:read_profile',    'Read own profile',             'user',      'read_profile'),
    ('10000000-0000-0000-0000-000000000002', 'user:update_profile',  'Update own profile',           'user',      'update_profile'),
    ('10000000-0000-0000-0000-000000000003', 'user:change_password', 'Change own password',          'user',      'change_password'),
    ('10000000-0000-0000-0000-000000000004', 'interview:create',     'Create an interview',          'interview', 'create'),
    ('10000000-0000-0000-0000-000000000005', 'interview:read',       'Read interviews',              'interview', 'read'),
    ('10000000-0000-0000-0000-000000000006', 'admin:list_users',     'List all users',               'admin',     'list_users'),
    ('10000000-0000-0000-0000-000000000007', 'admin:update_user',    'Update any user',              'admin',     'update_user'),
    ('10000000-0000-0000-0000-000000000008', 'admin:manage_roles',   'Manage roles and permissions', 'admin',     'manage_roles')
ON CONFLICT (name) DO NOTHING;

-- ADMIN gets all permissions
INSERT INTO role_permission (role_id, permission_id)
SELECT '00000000-0000-0000-0000-000000000001', permission_id FROM permission
ON CONFLICT DO NOTHING;

-- USER gets user-scoped and interview permissions
INSERT INTO role_permission (role_id, permission_id)
SELECT '00000000-0000-0000-0000-000000000002', permission_id
FROM permission
WHERE name IN (
    'user:read_profile', 'user:update_profile', 'user:change_password',
    'interview:create', 'interview:read'
)
ON CONFLICT DO NOTHING;
