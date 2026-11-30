package com.nmin.Identity_service.api.grpc;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;

/**
 * The test profile builds the schema from the entities and does not run Flyway, so the seed rows of
 * V20260703__init_schema.sql (roles, permissions, grants) are missing. This inserts the same rows.
 */
public final class RbacFixture {

    public static final UUID ADMIN_ROLE_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    public static final UUID USER_ROLE_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private static final List<String> USER_PERMISSIONS = List.of(
            "user:read_profile", "user:update_profile", "user:change_password", "interview:create", "interview:read");
    private static final List<String> ADMIN_ONLY_PERMISSIONS = List.of(
            "admin:list_users", "admin:update_user", "admin:manage_roles");

    private RbacFixture() {}

    /** Idempotent. */
    public static synchronized void seed(JdbcTemplate jdbc) {
        insertRole(jdbc, ADMIN_ROLE_ID, "ADMIN");
        insertRole(jdbc, USER_ROLE_ID, "USER");
        for (String name : USER_PERMISSIONS) {
            UUID permissionId = insertPermission(jdbc, name);
            grant(jdbc, USER_ROLE_ID, permissionId);
            grant(jdbc, ADMIN_ROLE_ID, permissionId);
        }
        for (String name : ADMIN_ONLY_PERMISSIONS) {
            grant(jdbc, ADMIN_ROLE_ID, insertPermission(jdbc, name));
        }
    }

    /** Adds the ADMIN role to the account registered with this email. Log in again afterwards to get its claims. */
    public static void makeAdmin(JdbcTemplate jdbc, String email) {
        UUID authId = jdbc.queryForObject("SELECT auth_id FROM auth WHERE email = ?", UUID.class, email);
        jdbc.update("INSERT INTO auth_role (auth_id, role_id, assigned_at, version, created_at, updated_at) "
                + "VALUES (?, ?, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", authId, ADMIN_ROLE_ID);
    }

    private static void insertRole(JdbcTemplate jdbc, UUID roleId, String name) {
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM role WHERE name = ?", Integer.class, name);
        if (existing == 0) {
            jdbc.update("INSERT INTO role (role_id, name, description, is_system, version, created_at, updated_at) "
                    + "VALUES (?, ?, ?, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", roleId, name, name + " role");
        }
    }

    private static UUID insertPermission(JdbcTemplate jdbc, String name) {
        List<UUID> existing = jdbc.queryForList("SELECT permission_id FROM permission WHERE name = ?", UUID.class, name);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        UUID id = UUID.randomUUID();
        String[] parts = name.split(":");
        jdbc.update("INSERT INTO permission (permission_id, name, description, resource, action, version, created_at, updated_at) "
                + "VALUES (?, ?, ?, ?, ?, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", id, name, name, parts[0], parts[1]);
        return id;
    }

    private static void grant(JdbcTemplate jdbc, UUID roleId, UUID permissionId) {
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM role_permission WHERE role_id = ? AND permission_id = ?", Integer.class, roleId, permissionId);
        if (existing == 0) {
            jdbc.update("INSERT INTO role_permission (role_id, permission_id, granted_at, version, created_at, updated_at) "
                    + "VALUES (?, ?, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", roleId, permissionId);
        }
    }
}
