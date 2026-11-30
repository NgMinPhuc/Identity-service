package com.nmin.Identity_service.application.auth.result;

public record TokenResult(
        String accessToken,
        String refreshToken,
        long expiresIn
) {}
