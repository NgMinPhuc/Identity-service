package com.nmin.Identity_service.application.auth.result;

public record IssueServiceTokenResult(
        String accessToken,
        long expiresIn,
        String tokenType
) {}
