package com.nmin.Identity_service.domain.auth.exception;

import com.nmin.Identity_service.domain.exception.IdentityException;

public class InvalidTokenException extends IdentityException {

    public InvalidTokenException() {
        super(AuthErrorCode.INVALID_TOKEN);
    }

    public InvalidTokenException(String detail) {
        super(AuthErrorCode.INVALID_TOKEN, detail);
    }
}
