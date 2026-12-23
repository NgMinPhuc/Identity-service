package com.nmin.Identity_service.application.user.command;

public record ListUsersCommand(int page, int size, String statusFilter, String roleFilter, String search, Long offset) {
    public ListUsersCommand(int page, int size, String statusFilter, String roleFilter, String search) {
        this(page, size, statusFilter, roleFilter, search, null);
    }

    public ListUsersCommand(int page, int size, String statusFilter, String search) {
        this(page, size, statusFilter, null, search, null);
    }

    public static ListUsersCommand byOffset(long offset, int size, String statusFilter, String roleFilter, String search) {
        int page = size > 0 ? (int) (offset / size) : 0;
        return new ListUsersCommand(page, size, statusFilter, roleFilter, search, offset);
    }

    public long resolvedOffset() {
        return offset != null ? offset : (long) page * size;
    }
}
