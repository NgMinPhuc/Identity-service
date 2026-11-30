package com.nmin.Identity_service.api.grpc.admin;

import com.nmin.Identity_service.api.grpc.CallerContext;
import com.nmin.Identity_service.application.user.command.GetUserCommand;
import com.nmin.Identity_service.application.user.command.ListPermissionsCommand;
import com.nmin.Identity_service.application.user.command.ListRolesCommand;
import com.nmin.Identity_service.application.user.command.ListUsersCommand;
import com.nmin.Identity_service.application.user.command.UpdateUserRoleCommand;
import com.nmin.Identity_service.application.user.command.UpdateUserStatusCommand;
import com.nmin.Identity_service.application.user.result.GetUserResult;
import com.nmin.Identity_service.application.user.result.ListPermissionsResult;
import com.nmin.Identity_service.application.user.result.ListRolesResult;
import com.nmin.Identity_service.application.user.result.ListUsersResult;
import com.nmin.Identity_service.application.user.result.UpdateUserRoleResult;
import com.nmin.Identity_service.application.user.result.UpdateUserStatusResult;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.identity.grpc.AuthProvider;
import com.nmin.identity.grpc.GetUserRequest;
import com.nmin.identity.grpc.GetUserResponse;
import com.nmin.identity.grpc.ListPermissionsRequest;
import com.nmin.identity.grpc.ListPermissionsResponse;
import com.nmin.identity.grpc.ListRolesRequest;
import com.nmin.identity.grpc.ListRolesResponse;
import com.nmin.identity.grpc.ListUsersRequest;
import com.nmin.identity.grpc.ListUsersResponse;
import com.nmin.identity.grpc.PageInfo;
import com.nmin.identity.grpc.PermissionInfo;
import com.nmin.identity.grpc.RoleAction;
import com.nmin.identity.grpc.RoleInfo;
import com.nmin.identity.grpc.UpdateUserRoleRequest;
import com.nmin.identity.grpc.UpdateUserRoleResponse;
import com.nmin.identity.grpc.UpdateUserStatusRequest;
import com.nmin.identity.grpc.UpdateUserStatusResponse;
import com.nmin.identity.grpc.UserStatus;
import com.nmin.identity.grpc.UserSummary;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class AdminGrpcMapper {

    // ── ListUsers ─────────────────────────────────────────────────────────────

    public ListUsersCommand toCommand(ListUsersRequest request) {
        return new ListUsersCommand(
                request.getPage(),
                request.getSize(),
                extractStatusFilter(request),
                extractSearch(request)
        );
    }

    public ListUsersResponse toResponse(ListUsersResult result, int page, int size) {
        List<UserSummary> summaries = result.users().stream()
                .map(u -> {
                    UserSummary.Builder builder = UserSummary.newBuilder()
                            .setUserId(u.userId() != null ? u.userId().toString() : "")
                            .setEmail(u.email() != null ? u.email() : "")
                            .setUsername(u.username() != null ? u.username() : "")
                            .setFullName(u.fullName() != null ? u.fullName() : "")
                            .setStatus(mapStatus(u.status()))
                            .setCreatedAt(u.createdAt() != null ? u.createdAt().toString() : "");
                    if (u.roles() != null) {
                        builder.addAllRoles(u.roles());
                    }
                    return builder.build();
                })
                .toList();

        return ListUsersResponse.newBuilder()
                .addAllUsers(summaries)
                .setPageInfo(buildPageInfo(page, size, result.totalCount()))
                .build();
    }

    // ── GetUser ──────────────────────────────────────────────────────────────

    public GetUserCommand toGetUserCommand(GetUserRequest request) {
        return new GetUserCommand(requireUuid(request.getUserId(), "user_id"));
    }

    public GetUserResponse toGetUserResponse(GetUserResult result) {
        GetUserResponse.Builder builder = GetUserResponse.newBuilder()
                .setUserId(result.userId().toString())
                .setStatus(mapStatus(result.status()))
                .setEmailVerified(result.emailVerified())
                .setAuthProvider(mapAuthProvider(result.authProvider()));

        if (result.email()       != null) builder.setEmail(result.email());
        if (result.username()    != null) builder.setUsername(result.username());
        if (result.fullName()    != null) builder.setFullName(result.fullName());
        if (result.avatarUrl()   != null) builder.setAvatarUrl(result.avatarUrl());
        if (result.bio()         != null) builder.setBio(result.bio());
        if (result.lastLoginAt() != null) builder.setLastLoginAt(result.lastLoginAt().toString());
        if (result.createdAt()   != null) builder.setCreatedAt(result.createdAt().toString());

        if (result.roles() != null) {
            result.roles().forEach(r -> builder.addRoles(
                    RoleInfo.newBuilder()
                            .setRoleId(r.roleId())
                            .setName(r.name())
                            .setIsSystem(r.isSystem())
                            .build()));
        }
        if (result.permissions() != null) {
            result.permissions().forEach(p -> builder.addPermissions(
                    PermissionInfo.newBuilder()
                            .setPermissionId(p.permissionId())
                            .setName(p.name())
                            .setResource(p.resource() != null ? p.resource() : "")
                            .setAction(p.action() != null ? p.action() : "")
                            .build()));
        }

        return builder.build();
    }

    // ── UpdateUserRole ────────────────────────────────────────────────────────

    public UpdateUserRoleCommand toUpdateUserRoleCommand(UpdateUserRoleRequest request) {
        UUID userId = requireUuid(request.getUserId(), "user_id");
        if (request.getAction() == RoleAction.ROLE_ACTION_UNSPECIFIED) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "action is required");
        }
        if (request.getAction() == RoleAction.ROLE_ACTION_REMOVE) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "ROLE_ACTION_REMOVE is not supported");
        }
        UUID roleId = requireUuid(request.getRoleId(), "role_id");
        return new UpdateUserRoleCommand(CallerContext.current(), userId, roleId);
    }

    public UpdateUserRoleResponse toUpdateUserRoleResponse(UpdateUserRoleResult result) {
        UpdateUserRoleResponse.Builder builder = UpdateUserRoleResponse.newBuilder()
                .setUserId(result.userId().toString());
        if (result.role() != null) {
            builder.addRoles(result.role());
        }
        return builder.build();
    }

    // ── UpdateUserStatus ──────────────────────────────────────────────────────

    public UpdateUserStatusCommand toUpdateUserStatusCommand(UpdateUserStatusRequest request) {
        UUID userId = requireUuid(request.getUserId(), "user_id");
        if (request.getStatus() == UserStatus.USER_STATUS_UNSPECIFIED) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "status is required");
        }
        String status = mapStatusToDomain(request.getStatus());
        return new UpdateUserStatusCommand(userId, status);
    }

    public UpdateUserStatusResponse toUpdateUserStatusResponse(UpdateUserStatusResult result) {
        return UpdateUserStatusResponse.newBuilder()
                .setUserId(result.userId().toString())
                .setStatus(mapStatus(result.status()))
                .build();
    }

    // ── ListRoles ─────────────────────────────────────────────────────────────

    public ListRolesCommand toListRolesCommand(ListRolesRequest request) {
        return new ListRolesCommand(request.getPage(), request.getSize());
    }

    public ListRolesResponse toListRolesResponse(ListRolesResult result, int page, int size) {
        List<RoleInfo> roles = result.roles().stream()
                .map(r -> RoleInfo.newBuilder()
                        .setRoleId(r.roleId().toString())
                        .setName(r.name())
                        .setIsSystem(r.isSystem())
                        .build())
                .toList();

        return ListRolesResponse.newBuilder()
                .addAllRoles(roles)
                .setPageInfo(buildPageInfo(page, size, result.totalCount()))
                .build();
    }

    // ── ListPermissions ───────────────────────────────────────────────────────

    public ListPermissionsCommand toListPermissionsCommand(ListPermissionsRequest request) {
        String resource = request.hasResourceFilter() ? request.getResourceFilter() : null;
        return new ListPermissionsCommand(request.getPage(), request.getSize(), resource);
    }

    public ListPermissionsResponse toListPermissionsResponse(ListPermissionsResult result, int page, int size) {
        List<PermissionInfo> perms = result.permissions().stream()
                .map(p -> PermissionInfo.newBuilder()
                        .setPermissionId(p.permissionId().toString())
                        .setName(p.name())
                        .setResource(p.resource() != null ? p.resource() : "")
                        .setAction(p.action() != null ? p.action() : "")
                        .build())
                .toList();

        return ListPermissionsResponse.newBuilder()
                .addAllPermissions(perms)
                .setPageInfo(buildPageInfo(page, size, result.totalCount()))
                .build();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private UUID requireUuid(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, field + " is required");
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, field + " must be a valid UUID");
        }
    }

    private String extractStatusFilter(ListUsersRequest request) {
        UserStatus status = request.getStatusFilter();
        if (status != null && status != UserStatus.USER_STATUS_UNSPECIFIED) {
            return mapStatusToDomain(status);
        }
        return null;
    }

    private String extractSearch(ListUsersRequest request) {
        if (request.getSearch() != null && !request.getSearch().isBlank()) {
            return request.getSearch().trim();
        }
        return null;
    }

    private UserStatus mapStatus(String status) {
        if (status == null) return UserStatus.USER_STATUS_UNSPECIFIED;
        return switch (status) {
            case "ACTIVE"   -> UserStatus.USER_STATUS_ACTIVE;
            case "INACTIVE" -> UserStatus.USER_STATUS_INACTIVE;
            case "BANNED"   -> UserStatus.USER_STATUS_BANNED;
            default         -> UserStatus.USER_STATUS_UNSPECIFIED;
        };
    }

    private String mapStatusToDomain(UserStatus status) {
        return switch (status) {
            case USER_STATUS_ACTIVE   -> "ACTIVE";
            case USER_STATUS_INACTIVE -> "INACTIVE";
            case USER_STATUS_BANNED   -> "BANNED";
            default                   -> "ACTIVE";
        };
    }

    private AuthProvider mapAuthProvider(String provider) {
        if (provider == null) return AuthProvider.AUTH_PROVIDER_UNSPECIFIED;
        return switch (provider) {
            case "LOCAL"  -> AuthProvider.AUTH_PROVIDER_LOCAL;
            case "GOOGLE" -> AuthProvider.AUTH_PROVIDER_GOOGLE;
            case "GITHUB" -> AuthProvider.AUTH_PROVIDER_GITHUB;
            default       -> AuthProvider.AUTH_PROVIDER_UNSPECIFIED;
        };
    }

    private PageInfo buildPageInfo(int page, int size, long totalElements) {
        int totalPages = size > 0 ? (int) Math.ceil((double) totalElements / size) : 0;
        return PageInfo.newBuilder()
                .setPage(page)
                .setSize(size)
                .setTotalElements(totalElements)
                .setTotalPages(totalPages)
                .build();
    }
}
