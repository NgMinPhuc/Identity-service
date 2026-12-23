package com.nmin.Identity_service.application.auth.gateway;

import java.util.UUID;

/**
 * Opaque refresh tokens. The raw token is returned once and never stored; implementations keep only a hash.
 * Every refresh token belongs to a family (one login); rotation stays inside the family.
 */
public interface RefreshTokenGateway {

    /** Starts a new family for a login and returns the raw token. */
    String issue(UUID userId);

    /**
     * Revokes the presented token and issues its successor in the same family.
     * Presenting an already-revoked token is treated as theft: the whole family is revoked and the call fails.
     *
     * @throws com.nmin.Identity_service.domain.auth.exception.InvalidTokenException unknown or reused token
     * @throws com.nmin.Identity_service.domain.auth.exception.TokenExpiredException token past its expiry
     */
    RotatedRefreshToken rotate(String rawToken);

    /**
     * Revokes the presented token; a token that is already revoked is a no-op.
     *
     * @throws com.nmin.Identity_service.domain.auth.exception.InvalidTokenException unknown token or owned by another user
     */
    void revoke(String rawToken, UUID expectedUserId);

    /** Revokes every active refresh token of the user. */
    void revokeAll(UUID userId);

    /** Deletes all refresh token rows of the user (used on account deletion). */
    default void deleteAll(UUID userId) {
        revokeAll(userId);
    }

    record RotatedRefreshToken(UUID userId, String newToken) {}
}
