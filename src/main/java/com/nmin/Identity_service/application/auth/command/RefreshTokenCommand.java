package com.nmin.Identity_service.application.auth.command;

public record RefreshTokenCommand(
        String refreshToken
) {}
