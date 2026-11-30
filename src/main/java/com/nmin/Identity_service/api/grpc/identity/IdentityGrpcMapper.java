package com.nmin.Identity_service.api.grpc.identity;

import com.nmin.identity.grpc.AuthProvider;
import com.nmin.identity.grpc.GetUserInfoResponse;
import com.nmin.identity.grpc.UserStatus;
import com.nmin.identity.grpc.ValidateTokenResponse;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class IdentityGrpcMapper {

    public ValidateTokenResponse toValidResponse(
            String userId,
            String email,
            String username,
            List<String> roles,
            List<String> permissions,
            long expiresAt) {

        return ValidateTokenResponse.newBuilder()
                .setValid(true)
                .setUserId(userId != null ? userId : "")
                .setEmail(email != null ? email : "")
                .setUsername(username != null ? username : "")
                .addAllRoles(roles)
                .addAllPermissions(permissions)
                .setExpiresAt(expiresAt)
                .build();
    }

    public ValidateTokenResponse toInvalidResponse(String errorMessage) {
        return ValidateTokenResponse.newBuilder()
                .setValid(false)
                .setErrorMessage(errorMessage != null ? errorMessage : "Token is invalid")
                .build();
    }

    public GetUserInfoResponse toGetUserInfoResponse(
            String userId,
            String email,
            String username,
            String fullName,
            String status,
            List<String> roles,
            List<String> permissions) {

        return GetUserInfoResponse.newBuilder()
                .setUserId(userId != null ? userId : "")
                .setEmail(email != null ? email : "")
                .setUsername(username != null ? username : "")
                .setFullName(fullName != null ? fullName : "")
                .setStatus(mapStatus(status))
                .addAllRoles(roles)
                .addAllPermissions(permissions)
                .build();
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
}
