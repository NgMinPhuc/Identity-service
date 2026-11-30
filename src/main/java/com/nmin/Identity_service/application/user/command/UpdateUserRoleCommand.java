package com.nmin.Identity_service.application.user.command;

import java.util.UUID;

public record UpdateUserRoleCommand(
        Caller caller,
        UUID userId,
        UUID roleId
) {}
