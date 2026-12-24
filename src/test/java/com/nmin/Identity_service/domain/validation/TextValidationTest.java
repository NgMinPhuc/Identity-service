package com.nmin.Identity_service.domain.validation;

import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.exception.IdentityException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TextValidationTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "o'brien@example.com",
            "user+tag@example.com",
            "first.last@example.com",
            "a.b.c@sub.example.com",
            "!#$%&'*+/=?^_`{|}~-@example.com",
            "user_123-test@example.org"
    })
    void validateEmail_acceptsRfc5322UnquotedLocalPartCharacters(String email) {
        assertThatCode(() -> TextValidation.validateEmail(email, AuthErrorCode.VALIDATION_FAILED))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            ".leading@example.com",
            "trailing.@example.com",
            "double..dot@example.com",
            "has space@example.com",
            "ctrl\u0007@example.com",
            "nguyễn@example.com",
            "no-at-sign.com",
            "@example.com"
    })
    void validateEmail_rejectsInvalidEmails(String email) {
        assertThatThrownBy(() -> TextValidation.validateEmail(email, AuthErrorCode.VALIDATION_FAILED))
                .isInstanceOf(IdentityException.class);
    }
}
