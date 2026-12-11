package com.nmin.Identity_service.domain.auth.event;

import java.time.LocalDateTime;

public record PasswordChangedEvent(String authId, LocalDateTime changedAt) {}
