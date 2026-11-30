package com.nmin.Identity_service.application.user.result;

import java.util.UUID;

public record PermissionSummary(
        UUID   permissionId,
        String name,
        String description,
        String resource,
        String action
) {}
