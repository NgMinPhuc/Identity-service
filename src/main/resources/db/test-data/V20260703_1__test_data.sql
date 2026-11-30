-- =============================================================
-- V20260703_1__test_data.sql
-- Seed test data for development environment
-- Password for all accounts is 'password' (BCrypt cost 12 hash)
-- =============================================================

-- 1. Insert Auth records (matching the partial unique index on email)
INSERT INTO auth (auth_id, provider, password_hash, email, email_verified)
VALUES
    (
        '00000000-0000-0000-0000-0000000000a1',
        'LOCAL',
        '$2a$12$vI8aWBnW3fF.K1aP0N92QOQe0y.4W1MuxF6.3W8d3W8d3W8d3W8de',
        'admin@example.com',
        TRUE
    ),
    (
        '00000000-0000-0000-0000-0000000000a2',
        'LOCAL',
        '$2a$12$vI8aWBnW3fF.K1aP0N92QOQe0y.4W1MuxF6.3W8d3W8d3W8d3W8de',
        'user@example.com',
        TRUE
    )
ON CONFLICT (email) WHERE deleted_at IS NULL DO NOTHING;

-- 2. Insert User records (matching the unique constraint on email)
INSERT INTO users (user_id, auth_id, email, username, full_name, avatar_url, bio, status)
VALUES
    (
        '00000000-0000-0000-0000-0000000000c1',
        '00000000-0000-0000-0000-0000000000a1',
        'admin@example.com',
        'admin',
        'System Administrator',
        'https://api.dicebear.com/7.x/bottts/svg?seed=admin',
        'I am the system administrator for the Identity Service.',
        'ACTIVE'
    ),
    (
        '00000000-0000-0000-0000-0000000000c2',
        '00000000-0000-0000-0000-0000000000a2',
        'user@example.com',
        'user',
        'Regular User',
        'https://api.dicebear.com/7.x/bottts/svg?seed=user',
        'Just a regular user on the platform.',
        'ACTIVE'
    )
ON CONFLICT (email) DO NOTHING;

-- 3. Map Auth to Roles
INSERT INTO auth_role (auth_id, role_id)
VALUES
    (
        '00000000-0000-0000-0000-0000000000a1',
        '00000000-0000-0000-0000-000000000001' -- ADMIN
    ),
    (
        '00000000-0000-0000-0000-0000000000a2',
        '00000000-0000-0000-0000-000000000002' -- USER
    )
ON CONFLICT DO NOTHING;
