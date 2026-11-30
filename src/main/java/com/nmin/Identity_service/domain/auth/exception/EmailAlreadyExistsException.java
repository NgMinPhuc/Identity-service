package com.nmin.Identity_service.domain.auth.exception;

import com.nmin.Identity_service.domain.exception.IdentityException;

public class EmailAlreadyExistsException extends IdentityException {

    public EmailAlreadyExistsException() {
        super(AuthErrorCode.EMAIL_ALREADY_EXISTS);
    }
}
