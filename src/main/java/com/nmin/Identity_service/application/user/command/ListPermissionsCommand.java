package com.nmin.Identity_service.application.user.command;

public record ListPermissionsCommand(int page, int size, String resourceFilter) {}
