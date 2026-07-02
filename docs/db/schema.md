# Database Schema — PostgreSQL

> Schema reflects Flyway migrations `V20260702__init_schema.sql` + `V20260703__add_missing_columns.sql`.

## Tables

### Table 1: USERS
```sql
CREATE TABLE IF NOT EXISTS users (
    user_id     VARCHAR(36)  PRIMARY KEY DEFAULT gen_random_uuid()::VARCHAR,
    email       VARCHAR(255) NOT NULL UNIQUE,
    username    VARCHAR(100) NOT NULL,
    full_name   VARCHAR(255),
    avatar_url  VARCHAR(500),
    bio         TEXT,
    status      VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    version     BIGINT       NOT NULL DEFAULT 0,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    deleted_at  TIMESTAMP WITH TIME ZONE
);

CREATE INDEX IF NOT EXISTS idx_users_email  ON users (email)  WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_users_status ON users (status) WHERE deleted_at IS NULL;
```

---

### Table 2: AUTH
```sql
CREATE TABLE IF NOT EXISTS auth (
    auth_id         VARCHAR(36)  PRIMARY KEY DEFAULT gen_random_uuid()::VARCHAR,
    user_id         VARCHAR(36)  NOT NULL REFERENCES users (user_id),
    provider        VARCHAR(50)  NOT NULL DEFAULT 'LOCAL',   -- LOCAL | GOOGLE | GITHUB
    provider_id     VARCHAR(255),                            -- user ID from the OAuth2 provider
    password_hash   VARCHAR(255),                            -- NULL for social-only accounts
    email           VARCHAR(255),
    email_verified  BOOLEAN      NOT NULL DEFAULT FALSE,
    last_login_at   TIMESTAMP WITH TIME ZONE,
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    deleted_at      TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_auth_user_provider UNIQUE (user_id, provider)
);

CREATE INDEX IF NOT EXISTS idx_auth_user_id     ON auth (user_id);
CREATE INDEX IF NOT EXISTS idx_auth_provider_id ON auth (provider, provider_id) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS idx_auth_email ON auth (email) WHERE deleted_at IS NULL;
```

---

### Table 3: ROLE
```sql
CREATE TABLE IF NOT EXISTS role (
    role_id     VARCHAR(36)  PRIMARY KEY DEFAULT gen_random_uuid()::VARCHAR,
    name        VARCHAR(100) NOT NULL UNIQUE,
    description VARCHAR(500),
    is_system   BOOLEAN      NOT NULL DEFAULT FALSE,  -- TRUE = cannot be deleted via admin API
    version     BIGINT       NOT NULL DEFAULT 0,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    deleted_at  TIMESTAMP WITH TIME ZONE
);

CREATE INDEX IF NOT EXISTS idx_role_name ON role (name) WHERE deleted_at IS NULL;
```

---

### Table 4: PERMISSION
```sql
CREATE TABLE IF NOT EXISTS permission (
    permission_id   VARCHAR(36)  PRIMARY KEY DEFAULT gen_random_uuid()::VARCHAR,
    name            VARCHAR(100) NOT NULL UNIQUE,  -- e.g. "interview:create"
    description     VARCHAR(500),
    resource        VARCHAR(100),                  -- e.g. "interview"
    action          VARCHAR(100),                  -- e.g. "create"
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    deleted_at      TIMESTAMP WITH TIME ZONE
);

CREATE INDEX IF NOT EXISTS idx_permission_name ON permission (name) WHERE deleted_at IS NULL;
```

---

### Table 5: ROLE_PERMISSION (M-N)
```sql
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
```

---

### Table 6: AUTH_ROLE (M-N)
```sql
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
```

> **Note:** There is no `refresh_tokens` table — refresh tokens are stored entirely in Redis (`refresh_token:{jti}`). Total: exactly **6 tables**.

---

## Relationships

```
USERS (1) ───── (1+) AUTH
                       │
                       │ (M:N) via AUTH_ROLE
                       ▼
                     ROLE
                       │
                       │ (M:N) via ROLE_PERMISSION
                       ▼
                   PERMISSION
```

---

## Seed Data

```sql
-- System roles (is_system=TRUE — must never be deleted or structurally modified)
INSERT INTO role (role_id, name, description, is_system)
VALUES
    ('00000000-0000-0000-0000-000000000001', 'ADMIN', 'System administrator with full access', TRUE),
    ('00000000-0000-0000-0000-000000000002', 'USER',  'Default role for all registered users', TRUE)
ON CONFLICT (name) DO NOTHING;

-- Base permissions (resource:action format)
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

-- ADMIN gets all permissions
INSERT INTO role_permission (role_id, permission_id)
SELECT '00000000-0000-0000-0000-000000000001', permission_id
FROM permission
ON CONFLICT DO NOTHING;

-- USER gets user-scoped + interview permissions
INSERT INTO role_permission (role_id, permission_id)
SELECT '00000000-0000-0000-0000-000000000002', permission_id
FROM permission
WHERE name IN ('user:read_profile', 'user:update_profile', 'user:change_password',
               'interview:create', 'interview:read')
ON CONFLICT DO NOTHING;
```
