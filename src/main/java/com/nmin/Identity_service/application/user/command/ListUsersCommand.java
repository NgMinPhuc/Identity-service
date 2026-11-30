package com.nmin.Identity_service.application.user.command;

public record ListUsersCommand(int page, int size, String statusFilter, String search) {}
