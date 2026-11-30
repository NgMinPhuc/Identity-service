package com.nmin.Identity_service.application.user.result;

import java.util.UUID;

public record RoleSummary(UUID roleId, String name, String description, boolean isSystem) {}
