package com.nmin.Identity_service.application.user.command;

import java.util.UUID;

/** @param userId target user; {@code null} means the caller's own profile */
public record UpdateProfileCommand(
        Caller caller,
        UUID userId,
        String username,
        String fullName,
        String bio,
        String avatarUrl
) {}
