package com.nmin.Identity_service.application.auth.usecase;

import com.nmin.Identity_service.application.auth.gateway.TokenGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.application.auth.result.ValidatedToken;
import com.nmin.Identity_service.domain.auth.exception.AccountSuspendedException;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.auth.exception.TokenExpiredException;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The single place that decides whether an access token is acceptable. Used by the
 * {@code ValidateToken} RPC and by the per-call JWT interceptor, so both always agree.
 * Read-only: one DB read of the token version, one DB read of the user. No blacklist: access tokens live 15 minutes.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ValidateTokenUseCase {

    TokenGateway tokenGateway;
    TokenVersionGateway tokenVersionGateway;
    UserRepository userRepository;

    /**
     * @throws TokenExpiredException   signature is valid but the token is past its expiry
     * @throws InvalidTokenException   bad signature/claims, wrong token type, revoked or superseded
     * @throws AccountSuspendedException the user exists but is not ACTIVE
     */
    @Transactional(readOnly = true)
    public ValidatedToken execute(String token) {
        if (token == null || token.isBlank()) {
            throw new InvalidTokenException("Token is required");
        }

        // 1. signature, issuer, expiry
        Map<String, Object> claims = tokenGateway.validateAndExtractClaims(token);

        // 2. refresh tokens carry no identity claims and must never authenticate a call
        if ("refresh".equals(claims.get("type"))) {
            throw new InvalidTokenException("Expected an access token");
        }

        String jti = claimAsString(claims, "jti");
        if (jti == null) {
            throw new InvalidTokenException("Malformed token claims");
        }
        long expiresAt = claimAsLong(claims, "exp");

        // Service tokens carry role SERVICE and have no user row in the DB.
        if ("service".equals(claims.get("type"))) {
            String clientId = claimAsString(claims, "sub");
            if (clientId == null || clientId.isBlank()) {
                throw new InvalidTokenException("Malformed service token claims");
            }
            return new ValidatedToken(
                    null,
                    null,
                    null,
                    clientId,
                    claimAsStringList(claims.get("roles")),
                    claimAsStringList(claims.get("permissions")),
                    expiresAt);
        }

        UUID authId = claimAsUuid(claims, "sub");
        UUID userId = claimAsUuid(claims, "userId");
        long tokenVersion = claimAsLong(claims, "tv");

        // 3. token_ver bump (password change, role change, ban); stored in the DB
        long currentVersion;
        try {
            currentVersion = tokenVersionGateway.current(userId);
        } catch (UserNotFoundException e) {
            throw new InvalidTokenException("User no longer exists");
        }
        if (tokenVersion != currentVersion) {
            log.warn("Token version mismatch for userId {} (token={}, current={})", userId, tokenVersion, currentVersion);
            throw new InvalidTokenException("Token has been superseded");
        }

        // 4. the account must still exist and be ACTIVE
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new InvalidTokenException("User no longer exists"));
        if (!user.isActive()) {
            log.warn("Token rejected: userId {} is not active", userId);
            throw new AccountSuspendedException();
        }

        return new ValidatedToken(
                authId,
                userId,
                claimAsString(claims, "email"),
                claimAsString(claims, "username"),
                claimAsStringList(claims.get("roles")),
                claimAsStringList(claims.get("permissions")),
                expiresAt);
    }

    private static String claimAsString(Map<String, Object> claims, String name) {
        return claims.get(name) instanceof String s ? s : null;
    }

    private static UUID claimAsUuid(Map<String, Object> claims, String name) {
        try {
            return UUID.fromString((String) claims.get(name));
        } catch (RuntimeException e) {
            throw new InvalidTokenException("Malformed token claims");
        }
    }

    private static long claimAsLong(Map<String, Object> claims, String name) {
        if (claims.get(name) instanceof Number n) {
            return n.longValue();
        }
        throw new InvalidTokenException("Malformed token claims");
    }

    private static List<String> claimAsStringList(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().filter(String.class::isInstance).map(String.class::cast).toList();
        }
        return List.of();
    }
}
