package com.nmin.Identity_service.application.auth.result;

import java.util.List;
import java.util.UUID;

/**
 * Identity claims of an access token that passed every check.
 *
 * @param expiresAt expiry as epoch seconds
 */
public record ValidatedToken(
        UUID authId,
        UUID userId,
        String email,
        String username,
        List<String> roles,
        List<String> permissions,
        long expiresAt
) {}
