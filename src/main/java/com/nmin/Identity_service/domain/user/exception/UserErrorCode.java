package com.nmin.Identity_service.domain.user.exception;

import com.nmin.Identity_service.domain.exception.ErrorCode;

public enum UserErrorCode implements ErrorCode {

    VALIDATION_FAILED("Invalid input for user operation"),
    USER_NOT_FOUND("User record not found"),
    USERNAME_ALREADY_EXISTS("An account with this username already exists"),
    INVALID_PAGE_SIZE("Page size must be between 1 and 100"),
    INVALID_PAGE_NUMBER("Page number must not be negative"),
    PERMISSION_DENIED("You do not have permission to access this resource"),
    ROLE_NOT_FOUND("Role not found"),
    CANNOT_CHANGE_OWN_ROLE("You cannot change your own role"),
    CANNOT_DISABLE_OWN_ACCOUNT("You cannot disable your own account"),
    LAST_ACTIVE_ADMIN("Cannot modify or delete the last active admin"),
    DOWNSTREAM_UNAVAILABLE("Downstream service unavailable while deleting account; please retry");

    private final String message;

    UserErrorCode(String message) {
        this.message = message;
    }

    @Override
    public String getMessage() {
        return message;
    }
}