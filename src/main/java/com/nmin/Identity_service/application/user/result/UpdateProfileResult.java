package com.nmin.Identity_service.application.user.result;

import java.time.LocalDateTime;
import java.util.UUID;

public record UpdateProfileResult(
        UUID userId,
        String email,
        String username,
        String fullName,
        String avatarUrl,
        String bio,
        LocalDateTime updatedAt
) {}
