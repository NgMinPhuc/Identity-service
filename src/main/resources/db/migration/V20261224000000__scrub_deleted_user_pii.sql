-- Scrub personal data from already soft-deleted users and auth records, and remove their refresh tokens.
-- Idempotent: safe to re-run.

UPDATE users
SET email      = CONCAT('deleted-', CAST(user_id AS VARCHAR), '@deleted.invalid'),
    username   = CONCAT('deleted_', REPLACE(CAST(user_id AS VARCHAR), '-', '')),
    full_name  = NULL,
    avatar_url = NULL,
    bio        = NULL,
    status     = 'INACTIVE',
    updated_at = CURRENT_TIMESTAMP
WHERE deleted_at IS NOT NULL
  AND (
      email <> CONCAT('deleted-', CAST(user_id AS VARCHAR), '@deleted.invalid')
      OR username <> CONCAT('deleted_', REPLACE(CAST(user_id AS VARCHAR), '-', ''))
      OR full_name IS NOT NULL
      OR avatar_url IS NOT NULL
      OR bio IS NOT NULL
      OR status = 'ACTIVE'
  );

UPDATE auth
SET email         = NULL,
    password_hash = NULL,
    provider_id   = NULL,
    updated_at    = CURRENT_TIMESTAMP
WHERE deleted_at IS NOT NULL
  AND (
      email IS NOT NULL
      OR password_hash IS NOT NULL
      OR provider_id IS NOT NULL
  );

DELETE FROM refresh_tokens
WHERE user_id IN (SELECT user_id FROM users WHERE deleted_at IS NOT NULL);
