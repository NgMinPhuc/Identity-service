package com.nmin.Identity_service.application.user.command;

public record ListUsersCommand(int page, int size, String statusFilter, String roleFilter, String search) {
    public ListUsersCommand(int page, int size, String statusFilter, String search) {
        this(page, size, statusFilter, null, search);
    }
}
