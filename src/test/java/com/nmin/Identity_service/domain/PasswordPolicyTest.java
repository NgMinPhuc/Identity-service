package com.nmin.Identity_service.domain;

import com.nmin.Identity_service.domain.auth.PasswordPolicy;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.exception.IdentityException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordPolicyTest {

    static Stream<String> over72Bytes() {
        return Stream.of("Aa1!" + "x".repeat(69), "Aa1!" + "é".repeat(35));
    }

    @Test
    void requireStrong_withValidPassword_passes() {
        assertThatCode(() -> PasswordPolicy.requireStrong("SecurePass1!")).doesNotThrowAnyException();
    }

    // Regression: only @$!%*?& used to count as special, so common passwords were rejected
    @ParameterizedTest
    @ValueSource(strings = {"Smoke-Test#2026x", "Secure_Pass1", "Secure.Pass1", "Secure^Pass1", "Pass1#word~"})
    void requireStrong_withAnyNonAlphanumericSymbol_passes(String password) {
        assertThatCode(() -> PasswordPolicy.requireStrong(password)).doesNotThrowAnyException();
    }

    @Test
    void requireStrong_withExactly72Bytes_passes() {
        String password = "Aa1!" + "x".repeat(68);
        assertThatCode(() -> PasswordPolicy.requireStrong(password)).doesNotThrowAnyException();
    }

    // BCrypt only uses the first 72 bytes; longer input must be rejected, not silently truncated
    // 73 ASCII bytes, and 39 chars that are 74 UTF-8 bytes (é = 2 bytes)
    @ParameterizedTest
    @MethodSource("over72Bytes")
    void requireStrong_withMoreThan72Bytes_throwsValidationFailed(String password) {
        assertThatThrownBy(() -> PasswordPolicy.requireStrong(password))
                .isInstanceOfSatisfying(IdentityException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.VALIDATION_FAILED));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "Short1!", "alllowercase1!", "NoDigitsHere!", "NoSpecial123", "Has Space1!",
            "Tab\tPass1!"})
    void requireStrong_withWeakPassword_throwsValidationFailed(String password) {
        assertThatThrownBy(() -> PasswordPolicy.requireStrong(password))
                .isInstanceOfSatisfying(IdentityException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.VALIDATION_FAILED));
    }
}
