package com.nmin.Identity_service.domain.permission;

import java.util.UUID;

public record Permission(UUID permissionId, String name, String description, String resource, String action) {}
