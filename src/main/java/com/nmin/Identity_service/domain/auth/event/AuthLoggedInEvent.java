package com.nmin.Identity_service.domain.auth.event;

import java.time.LocalDateTime;
import java.util.UUID;

public record AuthLoggedInEvent(
        UUID eventId,
        UUID authId,
        String email,
        LocalDateTime occurredAt
) {}
