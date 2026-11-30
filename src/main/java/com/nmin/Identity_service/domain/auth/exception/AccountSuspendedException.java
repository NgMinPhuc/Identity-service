package com.nmin.Identity_service.domain.auth.exception;

import com.nmin.Identity_service.domain.exception.IdentityException;

public class AccountSuspendedException extends IdentityException {

    public AccountSuspendedException() {
        super(AuthErrorCode.ACCOUNT_SUSPENDED);
    }
}
