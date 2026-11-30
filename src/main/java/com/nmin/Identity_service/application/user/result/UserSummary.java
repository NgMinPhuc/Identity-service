package com.nmin.Identity_service.application.user.result;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record UserSummary(
        UUID userId,
        String username,
        String email,
        String fullName,
        String status,
        List<String> roles,
        LocalDateTime createdAt
) {}
