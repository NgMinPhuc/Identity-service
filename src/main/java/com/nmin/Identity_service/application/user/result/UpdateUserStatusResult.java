package com.nmin.Identity_service.application.user.result;

import java.util.UUID;

public record UpdateUserStatusResult(UUID userId, String status) {}
