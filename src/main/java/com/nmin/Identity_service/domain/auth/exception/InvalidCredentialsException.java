package com.nmin.Identity_service.domain.auth.exception;

import com.nmin.Identity_service.domain.exception.IdentityException;

public class InvalidCredentialsException extends IdentityException {

    public InvalidCredentialsException() {
        super(AuthErrorCode.INVALID_CREDENTIALS);
    }
}
