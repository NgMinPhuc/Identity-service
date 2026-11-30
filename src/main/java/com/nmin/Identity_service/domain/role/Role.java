package com.nmin.Identity_service.domain.role;

import java.util.UUID;

public record Role(UUID roleId, String name, String description, boolean isSystem) {}
