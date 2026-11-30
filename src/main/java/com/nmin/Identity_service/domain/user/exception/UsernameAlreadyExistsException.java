package com.nmin.Identity_service.domain.user.exception;

import com.nmin.Identity_service.domain.exception.IdentityException;

public class UsernameAlreadyExistsException extends IdentityException {

    public UsernameAlreadyExistsException() {
        super(UserErrorCode.USERNAME_ALREADY_EXISTS);
    }

    public UsernameAlreadyExistsException(String detail) {
        super(UserErrorCode.USERNAME_ALREADY_EXISTS, detail);
    }
}
