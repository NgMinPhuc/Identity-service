package com.nmin.Identity_service.application.user;

import com.nmin.Identity_service.application.auth.gateway.PasswordGateway;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.application.user.command.DeleteAccountCommand;
import com.nmin.Identity_service.application.user.gateway.UserPurgeGateway;
import com.nmin.Identity_service.application.user.usecase.DeleteAccountUseCase;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.auth.exception.InvalidCredentialsException;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionOperations;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeleteAccountUseCaseTest {

    @Mock
    UserRepository userRepository;
    @Mock
    AuthRepository authRepository;
    @Mock
    PasswordGateway passwordGateway;
    @Mock
    UserPurgeGateway userPurgeGateway;
    @Mock
    RefreshTokenGateway refreshTokenGateway;
    @Mock
    TokenVersionGateway tokenVersionGateway;

    DeleteAccountUseCase useCase;

    UUID userId;
    UUID authId;
    User user;
    Auth auth;

    @BeforeEach
    void setUp() {
        useCase = new DeleteAccountUseCase(
                userRepository,
                authRepository,
                passwordGateway,
                userPurgeGateway,
                refreshTokenGateway,
                tokenVersionGateway,
                TransactionOperations.withoutTransaction());

        userId = UUID.randomUUID();
        authId = UUID.randomUUID();
        user = User.builder()
                .userId(userId)
                .authId(authId)
                .email("u@example.com")
                .username("user1")
                .build();
        auth = Auth.builder()
                .authId(authId)
                .email("u@example.com")
                .passwordHash("$2a$12$hash")
                .build();
    }

    @Test
    void execute_withValidPassword_purgesDownstreamThenDeletesLocally() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(authRepository.findById(authId)).thenReturn(Optional.of(auth));
        when(passwordGateway.matches("SecurePass1!", "$2a$12$hash")).thenReturn(true);

        useCase.execute(new DeleteAccountCommand(userId, "SecurePass1!"));

        InOrder order = inOrder(userPurgeGateway, refreshTokenGateway, tokenVersionGateway, userRepository, authRepository);
        order.verify(userPurgeGateway).purgeInterviewAndCv(userId);
        order.verify(refreshTokenGateway).deleteAll(userId);
        order.verify(tokenVersionGateway).increment(userId);
        order.verify(userRepository).delete(userId);
        order.verify(authRepository).delete(authId);
    }

    @Test
    void execute_withWrongPassword_throwsAndNeverCallsPurgeOrDelete() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(authRepository.findById(authId)).thenReturn(Optional.of(auth));
        when(passwordGateway.matches("wrong", "$2a$12$hash")).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(new DeleteAccountCommand(userId, "wrong")))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(userPurgeGateway, never()).purgeInterviewAndCv(any());
        verify(userRepository, never()).delete(any());
        verify(authRepository, never()).delete(any());
    }

    @Test
    void execute_withBlankPassword_throwsValidationFailed() {
        assertThatThrownBy(() -> useCase.execute(new DeleteAccountCommand(userId, " ")))
                .isInstanceOf(IdentityException.class)
                .extracting(e -> ((IdentityException) e).getErrorCode())
                .isEqualTo(AuthErrorCode.VALIDATION_FAILED);

        verify(userPurgeGateway, never()).purgeInterviewAndCv(any());
    }

    @Test
    void execute_whenDownstreamUnavailable_leavesLocalAccountIntactForRetry() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(authRepository.findById(authId)).thenReturn(Optional.of(auth));
        when(passwordGateway.matches("SecurePass1!", "$2a$12$hash")).thenReturn(true);
        doThrow(new IdentityException(UserErrorCode.DOWNSTREAM_UNAVAILABLE, "CV down"))
                .when(userPurgeGateway).purgeInterviewAndCv(userId);

        assertThatThrownBy(() -> useCase.execute(new DeleteAccountCommand(userId, "SecurePass1!")))
                .isInstanceOf(IdentityException.class)
                .extracting(e -> ((IdentityException) e).getErrorCode())
                .isEqualTo(UserErrorCode.DOWNSTREAM_UNAVAILABLE);

        verify(refreshTokenGateway, never()).deleteAll(any());
        verify(tokenVersionGateway, never()).increment(any());
        verify(userRepository, never()).delete(any());
        verify(authRepository, never()).delete(any());
    }

    @Test
    void execute_whenLastActiveAdmin_throwsLastActiveAdminAndNeverPurges() {
        user.setRole(null);
        user.setStatus("ACTIVE");
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(authRepository.findById(authId)).thenReturn(Optional.of(auth));
        when(passwordGateway.matches("SecurePass1!", "$2a$12$hash")).thenReturn(true);
        when(authRepository.findRoleNamesByAuthId(authId)).thenReturn(List.of("ADMIN"));
        when(userRepository.countActiveAdminsForUpdate()).thenReturn(1L);

        assertThatThrownBy(() -> useCase.execute(new DeleteAccountCommand(userId, "SecurePass1!")))
                .isInstanceOf(IdentityException.class)
                .extracting(e -> ((IdentityException) e).getErrorCode())
                .isEqualTo(UserErrorCode.LAST_ACTIVE_ADMIN);

        verify(userPurgeGateway, never()).purgeInterviewAndCv(any());
        verify(userRepository, never()).delete(any());
        verify(authRepository, never()).delete(any());
    }

    @Test
    void execute_whenLastActiveAdminInFinalTransaction_throwsAndSkipsLocalDelete() {
        user.setRole(null);
        user.setStatus("ACTIVE");
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(authRepository.findById(authId)).thenReturn(Optional.of(auth));
        when(passwordGateway.matches("SecurePass1!", "$2a$12$hash")).thenReturn(true);
        when(authRepository.findRoleNamesByAuthId(authId)).thenReturn(List.of("ADMIN"));
        when(userRepository.countActiveAdminsForUpdate()).thenReturn(2L, 1L);

        assertThatThrownBy(() -> useCase.execute(new DeleteAccountCommand(userId, "SecurePass1!")))
                .isInstanceOf(IdentityException.class)
                .extracting(e -> ((IdentityException) e).getErrorCode())
                .isEqualTo(UserErrorCode.LAST_ACTIVE_ADMIN);

        verify(userRepository, never()).delete(any());
        verify(authRepository, never()).delete(any());
    }
}
