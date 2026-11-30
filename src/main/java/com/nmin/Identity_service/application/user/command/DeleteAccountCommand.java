package com.nmin.Identity_service.application.user.command;

import java.util.UUID;

public record DeleteAccountCommand(
        UUID userId,
        String password
) {}
