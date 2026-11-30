package com.nmin.Identity_service.domain.auth;

import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.exception.IdentityException;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Complexity rule for new passwords; single source for Register and ChangePassword. */
public final class PasswordPolicy {

    // Special = any symbol that is not a letter, digit or whitespace; whitespace is not allowed at all
    private static final Pattern COMPLEXITY =
            Pattern.compile("^(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s])\\S{8,}$");

    // BCrypt only hashes the first 72 bytes, so longer passwords are rejected instead of truncated
    private static final int MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    /** @throws IdentityException {@link AuthErrorCode#VALIDATION_FAILED} when the password is too weak */
    public static void requireStrong(String rawPassword) {
        if (rawPassword == null
                || rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES
                || !COMPLEXITY.matcher(rawPassword).matches()) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED,
                    "Password must be 8 characters to 72 bytes, without spaces, and contain at least one "
                            + "uppercase letter, one digit, and one symbol");
        }
    }
}
