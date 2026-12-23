package com.nmin.Identity_service.application.auth;

import com.nmin.Identity_service.application.auth.command.RegisterCommand;
import com.nmin.Identity_service.application.auth.result.RegisterResult;
import com.nmin.Identity_service.application.auth.usecase.RegisterUseCase;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.exception.EmailAlreadyExistsException;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import com.nmin.Identity_service.infrastructure.security.BcryptPasswordService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegisterUseCaseTest {

    @Mock
    private AuthRepository authRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private BcryptPasswordService bcryptPasswordService;


    private RegisterUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new RegisterUseCase(authRepository, userRepository, bcryptPasswordService);
    }

    @Test
    void execute_withValidInput_savesAuthAndReturnsResult() {
        RegisterCommand command = new RegisterCommand(
                "alice@example.com", "SecurePass1!", "alice_99", "Alice Smith");

        UUID savedAuthId = UUID.randomUUID();
        Auth savedAuth = Auth.create("alice@example.com", "hashed_pw", "LOCAL", List.of());
        savedAuth.setAuthId(savedAuthId);

        User savedUser = User.create(savedAuthId, "alice@example.com", "alice_99", "Alice Smith");

        when(authRepository.findByEmail("alice@example.com")).thenReturn(Optional.empty());
        when(bcryptPasswordService.hash("SecurePass1!")).thenReturn("hashed_pw");
        when(authRepository.save(any(Auth.class))).thenReturn(savedAuth);
        when(userRepository.save(any(User.class))).thenReturn(savedUser);

        RegisterResult result = useCase.execute(command);

        verify(authRepository).save(any(Auth.class));
        verify(userRepository).save(any(User.class));
        assertThat(result.email()).isEqualTo(command.email());
        assertThat(result.username()).isEqualTo(command.username());
        assertThat(result.authId()).isEqualTo(savedAuthId);
        assertThat(result.message()).isNotBlank();
    }

    @Test
    void execute_withDuplicateEmail_throwsEmailAlreadyExistsException() {
        RegisterCommand command = new RegisterCommand(
                "existing@example.com", "SecurePass1!", "existing_user", "Existing User");

        Auth existingAuth = Auth.create("existing@example.com", "some_hash", "LOCAL", List.of());
        existingAuth.setAuthId(UUID.randomUUID());

        when(authRepository.findByEmail("existing@example.com")).thenReturn(Optional.of(existingAuth));

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(EmailAlreadyExistsException.class);

        verify(authRepository, never()).save(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void execute_withBlankEmail_throwsIdentityException() {
        RegisterCommand command = new RegisterCommand(
                "   ", "SecurePass1!", "alice_99", "Alice Smith");

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class);

        verify(authRepository, never()).findByEmail(any());
        verify(authRepository, never()).save(any());
    }

    @Test
    void execute_withInvalidEmailFormat_throwsIdentityException() {
        RegisterCommand command = new RegisterCommand(
                "not-an-email", "SecurePass1!", "alice_99", "Alice Smith");

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class);

        verify(authRepository, never()).findByEmail(any());
    }

    @Test
    void execute_withShortPassword_throwsIdentityException() {
        RegisterCommand command = new RegisterCommand(
                "alice@example.com", "abc", "alice_99", "Alice Smith");

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class);

        verify(authRepository, never()).findByEmail(any());
        verify(authRepository, never()).save(any());
    }

    @Test
    void execute_withBlankUsername_throwsIdentityException() {
        RegisterCommand command = new RegisterCommand(
                "alice@example.com", "SecurePass1!", "", "Alice Smith");

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class);

        verify(authRepository, never()).save(any());
    }

    @Test
    void execute_withInvalidUsername_throwsIdentityException() {
        // Username contains spaces — violates USERNAME_PATTERN
        RegisterCommand command = new RegisterCommand(
                "alice@example.com", "SecurePass1!", "al", "Alice Smith");

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class);

        verify(authRepository, never()).save(any());
    }

    @Test
    void execute_withUppercaseAndPaddedEmail_normalisesEmailBeforeLookupAndSave() {
        RegisterCommand command = new RegisterCommand(
                "  Alice@Example.COM ", "SecurePass1!", "alice_99", "Alice Smith");

        UUID savedAuthId = UUID.randomUUID();
        Auth savedAuth = Auth.create("alice@example.com", "hashed_pw", "LOCAL", List.of());
        savedAuth.setAuthId(savedAuthId);
        User savedUser = User.create(savedAuthId, "alice@example.com", "alice_99", "Alice Smith");

        when(authRepository.findByEmail("alice@example.com")).thenReturn(Optional.empty());
        when(bcryptPasswordService.hash("SecurePass1!")).thenReturn("hashed_pw");
        when(authRepository.save(any(Auth.class))).thenReturn(savedAuth);
        when(userRepository.save(any(User.class))).thenReturn(savedUser);

        RegisterResult result = useCase.execute(command);

        verify(authRepository).findByEmail("alice@example.com");
        assertThat(result.email()).isEqualTo("alice@example.com");
    }

    @Test
    void execute_withNulInFullName_throwsValidationFailed() {
        RegisterCommand command = new RegisterCommand(
                "alice@example.com", "SecurePass1!", "alice_99", "Alice\u0000Smith");

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("full_name");

        verify(authRepository, never()).save(any());
    }

    @Test
    void execute_withFullNameExceeding255Chars_throwsValidationFailed() {
        RegisterCommand command = new RegisterCommand(
                "alice@example.com", "SecurePass1!", "alice_99", "A".repeat(256));

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("full_name")
                .hasMessageContaining("255");

        verify(authRepository, never()).save(any());
    }

    @Test
    void execute_withNulInEmail_throwsValidationFailed() {
        RegisterCommand command = new RegisterCommand(
                "alice\u0000@example.com", "SecurePass1!", "alice_99", "Alice Smith");

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("email");

        verify(authRepository, never()).save(any());
    }

    @Test
    void execute_withEmailExceeding100Chars_throwsValidationFailed() {
        String longEmail = "a".repeat(90) + "@example.com";
        RegisterCommand command = new RegisterCommand(
                longEmail, "SecurePass1!", "alice_99", "Alice Smith");

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("email")
                .hasMessageContaining("100");

        verify(authRepository, never()).save(any());
    }

    @Test
    void execute_withPasswordExceeding72Bytes_throwsValidationFailed() {
        String longPassword = "A1!" + "x".repeat(70);
        RegisterCommand command = new RegisterCommand(
                "alice@example.com", longPassword, "alice_99", "Alice Smith");

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("72 bytes");

        verify(authRepository, never()).save(any());
    }
}
