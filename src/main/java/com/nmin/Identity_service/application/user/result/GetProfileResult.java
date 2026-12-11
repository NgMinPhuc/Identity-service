package com.nmin.Identity_service.application.user.result;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record GetProfileResult(
        UUID userId,
        String email,
        String username,
        String fullName,
        String avatarUrl,
        String bio,
        String status,
        List<String> roles,
        List<String> permissions,
        LocalDateTime createdAt
) {}
