package com.nmin.Identity_service.domain.exception;

public class IdentityException extends RuntimeException {

    private final ErrorCode errorCode;

    public IdentityException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public IdentityException(ErrorCode errorCode, String detail) {
        super(detail);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
