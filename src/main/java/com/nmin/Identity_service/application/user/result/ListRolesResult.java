package com.nmin.Identity_service.application.user.result;

import java.util.List;

public record ListRolesResult(List<RoleSummary> roles, long totalCount) {}
