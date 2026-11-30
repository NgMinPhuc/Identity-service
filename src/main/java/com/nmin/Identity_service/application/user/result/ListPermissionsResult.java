package com.nmin.Identity_service.application.user.result;

import java.util.List;

public record ListPermissionsResult(List<PermissionSummary> permissions, long totalCount) {}
