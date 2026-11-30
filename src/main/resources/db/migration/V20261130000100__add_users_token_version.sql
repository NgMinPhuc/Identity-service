-- token_ver used to live in Redis; the DB is now the only revocation source inside Identity.
-- Expand-only and backward compatible: existing rows start at 0.
-- Rollback: ALTER TABLE users DROP COLUMN token_version;
ALTER TABLE users ADD COLUMN token_version BIGINT NOT NULL DEFAULT 0;
