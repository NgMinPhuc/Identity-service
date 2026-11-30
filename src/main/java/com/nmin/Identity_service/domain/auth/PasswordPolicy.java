package com.nmin.Identity_service.domain.auth;

import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.exception.IdentityException;

import java.util.regex.Pattern;

/** Complexity rule for new passwords; single source for Register and ChangePassword. */
public final class PasswordPolicy {

    private static final Pattern COMPLEXITY =
            Pattern.compile("^(?=.*[A-Z])(?=.*\\d)(?=.*[@$!%*?&])[A-Za-z\\d@$!%*?&]{8,}$");

    private PasswordPolicy() {
    }

    /** @throws IdentityException {@link AuthErrorCode#VALIDATION_FAILED} when the password is too weak */
    public static void requireStrong(String rawPassword) {
        if (rawPassword == null || !COMPLEXITY.matcher(rawPassword).matches()) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED,
                    "Password must be at least 8 characters and contain at least one uppercase letter, "
                            + "one digit, and one special character");
        }
    }
}
