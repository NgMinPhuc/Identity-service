package com.nmin.Identity_service.application.auth.result;

import java.util.UUID;

public record LoginResult(
        String accessToken,
        String refreshToken,
        long expiresIn,
        String tokenType,
        UUID userId,
        String username,
        String avatarUrl
) {}
