package com.nmin.Identity_service.application.auth.result;

import java.util.UUID;

public record RegisterResult(
        UUID authId,
        String email,
        String username,
        String message
) {}
