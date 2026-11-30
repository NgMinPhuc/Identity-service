package com.nmin.Identity_service.application.auth.command;

import java.util.UUID;

public record ChangePasswordCommand(
        UUID authId,
        String oldPassword,
        String newPassword
) {}
