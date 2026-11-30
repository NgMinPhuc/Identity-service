package com.nmin.Identity_service.application.auth.result;

public enum BootstrapAdminResult {
    CREATED,
    ALREADY_ADMIN,
    /** The email belongs to a non-admin account; it is deliberately left unchanged. */
    EXISTING_NOT_PROMOTED
}
