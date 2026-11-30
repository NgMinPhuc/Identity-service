package com.nmin.Identity_service.domain.auth.exception;

import com.nmin.Identity_service.domain.exception.IdentityException;

public class TokenExpiredException extends IdentityException {

    public TokenExpiredException() {
        super(AuthErrorCode.TOKEN_EXPIRED);
    }
}
