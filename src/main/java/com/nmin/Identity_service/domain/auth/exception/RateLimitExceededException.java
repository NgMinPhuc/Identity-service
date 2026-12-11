package com.nmin.Identity_service.domain.auth.exception;

import com.nmin.Identity_service.domain.exception.IdentityException;

public class RateLimitExceededException extends IdentityException {

    public RateLimitExceededException() {
        super(AuthErrorCode.RATE_LIMIT_EXCEEDED);
    }
}
