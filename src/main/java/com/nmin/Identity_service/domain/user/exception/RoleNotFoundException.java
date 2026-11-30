package com.nmin.Identity_service.domain.user.exception;

import com.nmin.Identity_service.domain.exception.IdentityException;

public class RoleNotFoundException extends IdentityException {

    public RoleNotFoundException() {
        super(UserErrorCode.ROLE_NOT_FOUND);
    }
}
