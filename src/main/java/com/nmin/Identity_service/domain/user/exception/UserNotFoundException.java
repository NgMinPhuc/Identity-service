package com.nmin.Identity_service.domain.user.exception;

import com.nmin.Identity_service.domain.exception.IdentityException;

public class UserNotFoundException extends IdentityException {

    public UserNotFoundException() {
        super(UserErrorCode.USER_NOT_FOUND);
    }

    public UserNotFoundException(String detail) {
        super(UserErrorCode.USER_NOT_FOUND, detail);
    }
}