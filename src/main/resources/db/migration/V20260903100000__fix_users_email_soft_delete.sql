-- Fix C3: Drop the table-level UNIQUE constraint on email and replace with a partial unique index
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_email_key;

CREATE UNIQUE INDEX IF NOT EXISTS idx_users_email 
    ON users (email) 
    WHERE deleted_at IS NULL;
