package com.nmin.Identity_service.application.user.result;

import java.time.LocalDateTime;
import java.util.UUID;

public record UpdateUserRoleResult(
        UUID userId,
        String role,
        LocalDateTime updatedAt
) {}
