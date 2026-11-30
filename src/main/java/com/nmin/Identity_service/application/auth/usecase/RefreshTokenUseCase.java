package com.nmin.Identity_service.application.auth.usecase;

import com.nmin.Identity_service.application.auth.command.RefreshTokenCommand;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway.RotatedRefreshToken;
import com.nmin.Identity_service.application.auth.gateway.TokenGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.application.auth.result.TokenResult;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.exception.AccountSuspendedException;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.auth.exception.AuthNotFoundException;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RefreshTokenUseCase {

    AuthRepository authRepository;
    UserRepository userRepository;
    TokenGateway tokenGateway;
    RefreshTokenGateway refreshTokenGateway;
    TokenVersionGateway tokenVersionGateway;

    // Rotation and the account checks share one transaction, so a suspended user does not consume the token.
    // noRollbackFor: reuse detection revokes the whole token family and that write must survive the exception.
    @Transactional(noRollbackFor = InvalidTokenException.class)
    public TokenResult execute(RefreshTokenCommand command) {
        validateInput(command);

        // 1. rotate: old token revoked, successor issued; reuse of a revoked token revokes the family
        RotatedRefreshToken rotated = refreshTokenGateway.rotate(command.refreshToken().trim());

        // 2. account must still exist and be active
        User user = userRepository.findById(rotated.userId())
                .orElseThrow(() -> new InvalidTokenException("User no longer exists"));
        if (!user.isActive()) {
            log.warn("Refresh blocked for inactive userId: {}", user.getUserId());
            throw new AccountSuspendedException();
        }

        // 3. new access token with current roles/permissions
        Auth auth = authRepository.findById(user.getAuthId()).orElseThrow(AuthNotFoundException::new);
        List<String> roles = authRepository.findRoleNamesByAuthId(auth.getAuthId());
        List<String> permissions = authRepository.findPermissionNamesByAuthId(auth.getAuthId());
        UUID userId = user.getUserId();
        String accessToken = tokenGateway.generateAccessToken(
                auth, userId, user.getUsername(), roles, permissions, tokenVersionGateway.current(userId));

        log.info("Token refreshed for authId: {}", auth.getAuthId());
        return new TokenResult(accessToken, rotated.newToken(), TokenGateway.ACCESS_TOKEN_TTL_SECONDS);
    }

    private void validateInput(RefreshTokenCommand command) {
        if (command.refreshToken() == null || command.refreshToken().isBlank()) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED, "Refresh token is required");
        }
    }
}
