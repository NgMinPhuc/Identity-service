package com.nmin.Identity_service.application.user.command;

import java.util.UUID;

public record UpdateUserStatusCommand(Caller caller, UUID userId, String status) {
    public UpdateUserStatusCommand(UUID userId, String status) {
        this(null, userId, status);
    }
}
