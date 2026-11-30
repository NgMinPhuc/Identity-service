package com.nmin.Identity_service.domain.user.exception;

import com.nmin.Identity_service.domain.exception.IdentityException;

public class UserDomainException extends IdentityException {

    public UserDomainException(UserErrorCode code) {
        super(code);
    }

    public UserDomainException(UserErrorCode code, String detail) {
        super(code, detail);
    }
}
