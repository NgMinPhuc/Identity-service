INSERT INTO role (role_id, name, description, is_system)
VALUES ('00000000-0000-0000-0000-000000000003', 'SERVICE', 'Internal service-to-service role', TRUE)
ON CONFLICT (name) DO NOTHING;
