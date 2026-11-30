package com.nmin.Identity_service.api.grpc.user;


import com.nmin.Identity_service.api.grpc.CallerContext;
import com.nmin.Identity_service.application.user.command.GetProfileCommand;
import com.nmin.Identity_service.application.user.command.UpdateProfileCommand;
import com.nmin.Identity_service.application.user.result.GetProfileResult;
import com.nmin.Identity_service.application.user.result.UpdateProfileResult;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.identity.grpc.GetProfileRequest;
import com.nmin.identity.grpc.GetProfileResponse;
import com.nmin.identity.grpc.UpdateProfileRequest;
import com.nmin.identity.grpc.UpdateProfileResponse;
import com.nmin.identity.grpc.UserStatus;
import org.springframework.stereotype.Component;

import java.time.ZoneOffset;
import java.util.UUID;

@Component
public class UserGrpcMapper {

    public GetProfileCommand toCommand(GetProfileRequest request) {
        // ownership (self vs admin) is enforced in the use case, not here
        return new GetProfileCommand(CallerContext.current(), parseOptionalUserId(request.getUserId()));
    }

    public GetProfileResponse toResponse(GetProfileResult result) {
        GetProfileResponse.Builder builder = GetProfileResponse.newBuilder()
                .setUserId(result.userId().toString())
                .setStatus(mapStatus(result.status()))
                .addAllRoles(result.roles())
                .addAllPermissions(result.permissions());

        if (result.email()     != null) builder.setEmail(result.email());
        if (result.username()  != null) builder.setUsername(result.username());
        if (result.fullName()  != null) builder.setFullName(result.fullName());
        if (result.avatarUrl() != null) builder.setAvatarUrl(result.avatarUrl());
        if (result.bio()       != null) builder.setBio(result.bio());
        if (result.createdAt() != null) builder.setCreatedAt(result.createdAt().toString());

        return builder.build();
    }

    public UpdateProfileCommand toUpdateCommand(UpdateProfileRequest request) {
        return new UpdateProfileCommand(
                CallerContext.current(),
                parseOptionalUserId(request.getUserId()),
                request.hasUsername()  ? request.getUsername()  : null,
                request.hasFullName()  ? request.getFullName()  : null,
                request.hasBio()       ? request.getBio()       : null,
                request.hasAvatarUrl() ? request.getAvatarUrl() : null
        );
    }

    public UpdateProfileResponse toUpdateResponse(UpdateProfileResult result) {
        UpdateProfileResponse.Builder builder = UpdateProfileResponse.newBuilder()
                .setUserId(result.userId().toString());

        if (result.email()     != null) builder.setEmail(result.email());
        if (result.username()  != null) builder.setUsername(result.username());
        if (result.fullName()  != null) builder.setFullName(result.fullName());
        if (result.avatarUrl() != null) builder.setAvatarUrl(result.avatarUrl());
        if (result.bio()       != null) builder.setBio(result.bio());
        if (result.updatedAt() != null) builder.setUpdatedAt(result.updatedAt().atOffset(ZoneOffset.UTC).toString());

        return builder.build();
    }


    /** Blank means "the caller's own profile" ({@code null}); anything else must be a UUID. */
    private UUID parseOptionalUserId(String rawId) {
        if (rawId == null || rawId.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(rawId);
        } catch (IllegalArgumentException e) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "user_id must be a valid UUID");
        }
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
