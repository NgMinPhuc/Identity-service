package com.nmin.Identity_service.application.auth.usecase;

import com.nmin.Identity_service.application.auth.command.LogoutCommand;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenGateway;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.auth.exception.TokenExpiredException;
import com.nmin.Identity_service.domain.exception.IdentityException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LogoutUseCase {

    TokenGateway tokenGateway;
    RefreshTokenGateway refreshTokenGateway;

    // Access tokens are not blacklisted: they live 15 minutes and logout ends the session by revoking its refresh token.
    public void execute(LogoutCommand command) {
        validateInput(command);

        // an expired access token still proves who is logging out
        Map<String, Object> accessClaims;
        try {
            accessClaims = tokenGateway.validateAndExtractClaims(command.accessToken());
        } catch (TokenExpiredException e) {
            accessClaims = tokenGateway.parseClaimsIgnoreExpiry(command.accessToken());
        }

        UUID userId;
        try {
            userId = UUID.fromString((String) accessClaims.get("userId"));
        } catch (RuntimeException e) {
            throw new InvalidTokenException("Malformed token claims");
        }

        // the refresh token must belong to the same user as the access token
        refreshTokenGateway.revoke(command.refreshToken().trim(), userId);

        log.info("Logout successful for userId: {}", userId);
    }

    private void validateInput(LogoutCommand command) {
        if (command.accessToken() == null || command.accessToken().isBlank()) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED, "Access token is required");
        }
        if (command.refreshToken() == null || command.refreshToken().isBlank()) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED, "Refresh token is required");
        }
    }
}
