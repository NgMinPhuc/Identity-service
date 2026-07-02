-- =============================================================
-- Add missing columns to match API contract
-- users: full_name, avatar_url, bio
-- auth: email, email_verified, last_login_at
-- permission: resource, action
-- =============================================================

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS full_name  VARCHAR(255),
    ADD COLUMN IF NOT EXISTS avatar_url VARCHAR(500),
    ADD COLUMN IF NOT EXISTS bio        TEXT;

ALTER TABLE auth
    ADD COLUMN IF NOT EXISTS email          VARCHAR(255),
    ADD COLUMN IF NOT EXISTS email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS last_login_at  TIMESTAMP WITH TIME ZONE;

CREATE UNIQUE INDEX IF NOT EXISTS idx_auth_email
    ON auth (email) WHERE deleted_at IS NULL;

ALTER TABLE permission
    ADD COLUMN IF NOT EXISTS resource VARCHAR(100),
    ADD COLUMN IF NOT EXISTS action   VARCHAR(100);

-- Backfill resource/action from seeded name (format: resource:action)
UPDATE permission
SET resource = SPLIT_PART(name, ':', 1),
    action   = SPLIT_PART(name, ':', 2)
WHERE resource IS NULL;
