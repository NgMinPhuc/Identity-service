package com.nmin.Identity_service.domain.auth.exception;

import com.nmin.Identity_service.domain.exception.ErrorCode;

public enum AuthErrorCode implements ErrorCode {

    VALIDATION_FAILED("One or more required fields are missing or invalid"),
    INVALID_CREDENTIALS("Invalid email or password"),
    EMAIL_ALREADY_EXISTS("An account with this email already exists"),
    AUTH_NOT_FOUND("Authentication record not found"),
    INVALID_TOKEN("The provided token is invalid"),
    TOKEN_EXPIRED("The provided token has expired"),
    RATE_LIMIT_EXCEEDED("Too many attempts. Please try again later."),
    ACCOUNT_SUSPENDED("Account is suspended"),
    ACCOUNT_CREATED_LOGIN_FAILED("Account created, but automatic login failed; please log in");

    private final String message;

    AuthErrorCode(String message) {
        this.message = message;
    }

    @Override
    public String getMessage() {
        return message;
    }
}
