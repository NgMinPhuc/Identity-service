package com.nmin.Identity_service.domain;

import com.nmin.Identity_service.domain.auth.PasswordPolicy;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.exception.IdentityException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordPolicyTest {

    @Test
    void requireStrong_withValidPassword_passes() {
        assertThatCode(() -> PasswordPolicy.requireStrong("SecurePass1!")).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "Short1!", "alllowercase1!", "NoDigitsHere!", "NoSpecial123", "Has Space1!"})
    void requireStrong_withWeakPassword_throwsValidationFailed(String password) {
        assertThatThrownBy(() -> PasswordPolicy.requireStrong(password))
                .isInstanceOfSatisfying(IdentityException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.VALIDATION_FAILED));
    }
}
