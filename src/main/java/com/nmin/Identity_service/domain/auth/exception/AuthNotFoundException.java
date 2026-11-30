package com.nmin.Identity_service.domain.auth.exception;

import com.nmin.Identity_service.domain.exception.IdentityException;

public class AuthNotFoundException extends IdentityException {

    public AuthNotFoundException() {
        super(AuthErrorCode.AUTH_NOT_FOUND);
    }

    public AuthNotFoundException(String detail) {
        super(AuthErrorCode.AUTH_NOT_FOUND, detail);
    }
}
