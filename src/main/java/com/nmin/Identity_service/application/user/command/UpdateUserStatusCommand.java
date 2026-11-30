package com.nmin.Identity_service.application.user.command;

import java.util.UUID;

public record UpdateUserStatusCommand(UUID userId, String status) {}
