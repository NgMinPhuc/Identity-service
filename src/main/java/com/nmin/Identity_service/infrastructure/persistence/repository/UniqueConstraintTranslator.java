package com.nmin.Identity_service.infrastructure.persistence.repository;

import com.nmin.Identity_service.domain.auth.exception.EmailAlreadyExistsException;
import com.nmin.Identity_service.domain.user.exception.UsernameAlreadyExistsException;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Locale;

/**
 * Translates DB unique-index violations into domain exceptions so the delivery layer
 * never needs to know index names. Concurrent requests can pass the optimistic
 * "already exists" check and hit these indexes (see V20260703__init_schema.sql).
 */
final class UniqueConstraintTranslator {

    private static final String AUTH_EMAIL_INDEX = "idx_auth_email";
    private static final String USERS_EMAIL_INDEX = "idx_users_email";
    private static final String USERS_USERNAME_INDEX = "idx_users_username";

    private UniqueConstraintTranslator() {
    }

    /** Returns the domain exception for a known unique index, otherwise the original exception. */
    static RuntimeException translate(DataIntegrityViolationException e) {
        String cause = e.getMostSpecificCause().getMessage();
        if (cause == null) {
            return e;
        }
        String normalized = cause.toLowerCase(Locale.ROOT);
        if (normalized.contains(AUTH_EMAIL_INDEX) || normalized.contains(USERS_EMAIL_INDEX)) {
            return new EmailAlreadyExistsException();
        }
        if (normalized.contains(USERS_USERNAME_INDEX)) {
            return new UsernameAlreadyExistsException();
        }
        return e;
    }
}
