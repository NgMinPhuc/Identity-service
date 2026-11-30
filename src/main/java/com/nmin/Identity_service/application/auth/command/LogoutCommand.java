package com.nmin.Identity_service.application.auth.command;

public record LogoutCommand(
        String accessToken,
        String refreshToken
) {}
