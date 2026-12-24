package com.nmin.Identity_service.domain.validation;

import com.nmin.Identity_service.domain.exception.ErrorCode;
import com.nmin.Identity_service.domain.exception.IdentityException;

import java.util.regex.Pattern;

/**
 * Shared validation for incoming user text fields (names and emails) across Register and UpdateProfile.
 */
public final class TextValidation {

    public static final int MAX_NAME_LENGTH = 255;
    public static final int MAX_EMAIL_LENGTH = 100;

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+(?:\\.[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+)*@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private TextValidation() {
    }

    public static boolean containsControlChars(String value) {
        if (value == null) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    public static void validateName(String value, String fieldName, ErrorCode errorCode) {
        if (value == null || value.isBlank()) {
            throw new IdentityException(errorCode, fieldName + " must not be blank");
        }
        if (containsControlChars(value)) {
            throw new IdentityException(errorCode, fieldName + " must not contain control characters");
        }
        if (value.length() > MAX_NAME_LENGTH) {
            throw new IdentityException(
                    errorCode, fieldName + " must not exceed " + MAX_NAME_LENGTH + " characters");
        }
    }

    public static void validateEmail(String value, ErrorCode errorCode) {
        if (value == null || value.isBlank()) {
            throw new IdentityException(errorCode, "email must not be blank");
        }
        if (containsControlChars(value)) {
            throw new IdentityException(errorCode, "email must not contain control characters");
        }
        String trimmed = value.trim();
        if (trimmed.length() > MAX_EMAIL_LENGTH) {
            throw new IdentityException(
                    errorCode, "email must not exceed " + MAX_EMAIL_LENGTH + " characters");
        }
        if (!EMAIL_PATTERN.matcher(trimmed).matches()) {
            throw new IdentityException(errorCode, "Email format is invalid");
        }
    }
}
