-- Refresh tokens move from Redis to Postgres (docs/identity-service: refresh tokens live in the DB).
-- Only the SHA-256 hex of the opaque token is stored. Rotation keeps family_id; reuse of a revoked
-- token revokes the whole family. Portable SQL (no partial indexes, no PG-only functions).
-- Rollback: DROP TABLE refresh_tokens;  (all sessions are lost, users log in again)
CREATE TABLE IF NOT EXISTS refresh_tokens (
    id           UUID         PRIMARY KEY,
    user_id      UUID         NOT NULL REFERENCES users (user_id),
    token_hash   VARCHAR(64)  NOT NULL,
    family_id    UUID         NOT NULL,
    expires_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at   TIMESTAMP WITH TIME ZONE,
    replaced_by  UUID,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_refresh_tokens_token_hash UNIQUE (token_hash)
);

CREATE INDEX IF NOT EXISTS idx_refresh_tokens_user_id   ON refresh_tokens (user_id);
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_family_id ON refresh_tokens (family_id);
