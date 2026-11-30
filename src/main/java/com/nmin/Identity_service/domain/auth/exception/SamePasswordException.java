package com.nmin.Identity_service.domain.auth.exception;

import com.nmin.Identity_service.domain.exception.IdentityException;

public class SamePasswordException extends IdentityException {

    public SamePasswordException(String authId) {
        super(AuthErrorCode.SAME_AS_OLD_PASSWORD, "authId=" + authId);
    }
}
