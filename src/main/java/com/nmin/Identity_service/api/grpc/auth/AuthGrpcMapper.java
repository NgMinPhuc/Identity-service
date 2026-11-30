package com.nmin.Identity_service.api.grpc.auth;

import com.nmin.Identity_service.application.auth.command.ChangePasswordCommand;
import com.nmin.Identity_service.application.auth.command.LoginCommand;
import com.nmin.Identity_service.application.auth.result.LoginResult;
import com.nmin.Identity_service.application.auth.command.LogoutCommand;
import com.nmin.Identity_service.application.auth.command.RefreshTokenCommand;
import com.nmin.Identity_service.application.auth.command.RegisterCommand;
import com.nmin.Identity_service.application.auth.result.RegisterResult;
import com.nmin.Identity_service.application.auth.result.TokenResult;
import com.nmin.identity.grpc.ChangePasswordRequest;
import com.nmin.identity.grpc.LoginRequest;
import com.nmin.identity.grpc.LoginResponse;
import com.nmin.identity.grpc.UserProfile;
import com.nmin.identity.grpc.LogoutRequest;
import com.nmin.identity.grpc.LogoutResponse;
import com.nmin.identity.grpc.RefreshTokenRequest;
import com.nmin.identity.grpc.RefreshTokenResponse;
import com.nmin.identity.grpc.RegisterRequest;
import com.nmin.identity.grpc.RegisterResponse;
import org.springframework.stereotype.Component;

@Component
public class AuthGrpcMapper {

    public RegisterCommand toCommand(RegisterRequest request) {
        return new RegisterCommand(
                request.getEmail(),
                request.getPassword(),
                request.getUsername(),
                request.getFullName()
                );
    }

    public RegisterResponse toResponse(RegisterResult result) {
        RegisterResponse.Builder builder = RegisterResponse.newBuilder()
                .setAuthId(result.authId().toString());
        if (result.email() != null) builder.setEmail(result.email());
        if (result.username() != null) builder.setUsername(result.username());
        if (result.message() != null) builder.setMessage(result.message());
        return builder.build();
    }

    public LoginCommand toCommand(LoginRequest request) {
        return new LoginCommand(
            request.getEmail(), 
            request.getPassword()
            );
    }

    public LoginResponse toResponse(LoginResult result) {
        UserProfile.Builder userBuilder = UserProfile.newBuilder()
                .setUserId(result.userId().toString());
        if (result.username() != null) userBuilder.setUsername(result.username());
        if (result.avatarUrl() != null) userBuilder.setAvatarUrl(result.avatarUrl());
        UserProfile user = userBuilder.build();

        return LoginResponse.newBuilder()
                .setAccessToken(result.accessToken())
                .setRefreshToken(result.refreshToken())
                .setExpiresIn(result.expiresIn())
                .setTokenType(result.tokenType())
                .setUser(user)
                .build();
    }

    public RefreshTokenCommand toCommand(RefreshTokenRequest request) {
        return new RefreshTokenCommand(request.getRefreshToken());
    }

    public RefreshTokenResponse toResponse(TokenResult result) {
        return RefreshTokenResponse.newBuilder()
                .setAccessToken(result.accessToken())
                .setRefreshToken(result.refreshToken())
                .setExpiresIn(result.expiresIn())
                .build();
    }

    public LogoutCommand toCommand(LogoutRequest request) {
        return new LogoutCommand(
            request.getAccessToken(), 
            request.getRefreshToken()
            );
    }

    public LogoutResponse toLogoutResponse(String message) {
        return LogoutResponse.newBuilder()
                .setMessage(message)
                .build();
    }

    public ChangePasswordCommand toChangePasswordCommand(ChangePasswordRequest request) {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getPrincipal() == null || auth.getPrincipal().equals("anonymousUser")) {
            throw new com.nmin.Identity_service.domain.auth.exception.InvalidTokenException("Authentication is required");
        }
        String rawAuthId = (String) auth.getDetails();
        if (rawAuthId == null || rawAuthId.isBlank()) {
            throw new com.nmin.Identity_service.domain.auth.exception.InvalidTokenException("Auth ID not found in token context");
        }
        java.util.UUID authId;
        try {
            authId = java.util.UUID.fromString(rawAuthId);
        } catch (IllegalArgumentException e) {
            throw new com.nmin.Identity_service.domain.exception.IdentityException(com.nmin.Identity_service.domain.auth.exception.AuthErrorCode.VALIDATION_FAILED, "Invalid auth ID format in token");
        }
        if (request.getOldPassword().isBlank() || request.getNewPassword().isBlank()) {
            throw new com.nmin.Identity_service.domain.exception.IdentityException(com.nmin.Identity_service.domain.auth.exception.AuthErrorCode.VALIDATION_FAILED, "old_password and new_password are required");
        }
        return new ChangePasswordCommand(authId, request.getOldPassword(), request.getNewPassword());
    }
}
