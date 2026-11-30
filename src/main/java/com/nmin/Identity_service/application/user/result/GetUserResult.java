package com.nmin.Identity_service.application.user.result;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record GetUserResult(
        UUID   userId,
        String email,
        String username,
        String fullName,
        String avatarUrl,
        String bio,
        String status,
        List<RoleDetail>       roles,
        List<PermissionDetail> permissions,
        String authProvider,
        boolean emailVerified,
        LocalDateTime lastLoginAt,
        LocalDateTime createdAt
) {
    public record RoleDetail(String roleId, String name, boolean isSystem) {}
    public record PermissionDetail(String permissionId, String name, String resource, String action) {}
}
