package com.nmin.Identity_service.application.auth.command;

public record LoginCommand(
        String email,
        String password
) {}
