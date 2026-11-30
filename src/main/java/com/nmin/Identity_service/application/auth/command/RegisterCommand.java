package com.nmin.Identity_service.application.auth.command;

public record RegisterCommand(
        String email,
        String password,
        String username,
        String fullName
) {}
