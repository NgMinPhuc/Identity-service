package com.nmin.Identity_service.infrastructure.persistence.repository;

import com.nmin.Identity_service.domain.auth.exception.EmailAlreadyExistsException;
import com.nmin.Identity_service.domain.user.exception.UsernameAlreadyExistsException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;

class UniqueConstraintTranslatorTest {

    private static DataIntegrityViolationException violation(String message) {
        return new DataIntegrityViolationException("could not execute statement", new RuntimeException(message));
    }

    @Test
    void translate_withAuthEmailIndex_returnsEmailAlreadyExists() {
        RuntimeException result = UniqueConstraintTranslator.translate(
                violation("ERROR: duplicate key value violates unique constraint \"idx_auth_email\""));

        assertThat(result).isInstanceOf(EmailAlreadyExistsException.class);
    }

    @Test
    void translate_withUsersEmailIndex_returnsEmailAlreadyExists() {
        RuntimeException result = UniqueConstraintTranslator.translate(
                violation("duplicate key value violates unique constraint \"idx_users_email\""));

        assertThat(result).isInstanceOf(EmailAlreadyExistsException.class);
    }

    @Test
    void translate_withUsernameIndex_returnsUsernameAlreadyExists() {
        RuntimeException result = UniqueConstraintTranslator.translate(
                violation("duplicate key value violates unique constraint \"IDX_USERS_USERNAME\""));

        assertThat(result).isInstanceOf(UsernameAlreadyExistsException.class);
    }

    @Test
    void translate_withUnknownConstraint_returnsOriginalException() {
        DataIntegrityViolationException original = violation("violates not-null constraint \"full_name\"");

        assertThat(UniqueConstraintTranslator.translate(original)).isSameAs(original);
    }
}
