package com.nmin.Identity_service.domain.user.event;

import java.time.LocalDateTime;
import java.util.UUID;

public record UserRoleUpdatedEvent(
        UUID userId,
        String oldRole,
        String newRole,
        LocalDateTime occurredAt) {}
