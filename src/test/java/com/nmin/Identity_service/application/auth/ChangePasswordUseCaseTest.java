package com.nmin.Identity_service.application.auth;

import com.nmin.Identity_service.application.auth.command.ChangePasswordCommand;
import com.nmin.Identity_service.application.auth.usecase.ChangePasswordUseCase;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.exception.AuthNotFoundException;
import com.nmin.Identity_service.domain.auth.exception.InvalidCredentialsException;
import com.nmin.Identity_service.domain.auth.exception.SamePasswordException;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.infrastructure.security.BcryptPasswordService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nmin.Identity_service.application.user.usecase.BasicUserProfileUseCase;
import com.nmin.Identity_service.domain.user.User;

@ExtendWith(MockitoExtension.class)
class ChangePasswordUseCaseTest {

    @Mock
    private AuthRepository authRepository;

    @Mock
    private BcryptPasswordService bcryptPasswordService;

    @Mock
    private BasicUserProfileUseCase basicUserProfileUseCase;

    @Mock
    private com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway refreshTokenGateway;

    @Mock
    private com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway tokenVersionGateway;


    private ChangePasswordUseCase useCase;

    private final UUID authId = UUID.randomUUID();
    private Auth auth;
    private ChangePasswordCommand command;

    @BeforeEach
    void setUp() {
        useCase = new ChangePasswordUseCase(authRepository, bcryptPasswordService, basicUserProfileUseCase,
                refreshTokenGateway, tokenVersionGateway);

        auth = Auth.create("user@example.com", "old_hash", "LOCAL", List.of());
        auth.setAuthId(authId);

        command = new ChangePasswordCommand(authId, "OldPass123!", "NewPass123!");
    }

    @Test
    void execute_withValidOldPassword_updatesPasswordHash() {
        when(authRepository.findById(authId)).thenReturn(Optional.of(auth));
        when(bcryptPasswordService.matches("OldPass123!", "old_hash")).thenReturn(true);
        when(bcryptPasswordService.matches("NewPass123!", "old_hash")).thenReturn(false);
        when(bcryptPasswordService.hash("NewPass123!")).thenReturn("new_hash");
        User user = User.create(authId, "user@example.com", "user123", "Test User");
        when(basicUserProfileUseCase.execute(authId)).thenReturn(user);

        assertThatCode(() -> useCase.execute(command)).doesNotThrowAnyException();

        verify(authRepository).updatePasswordHash(eq(authId), eq("new_hash"));
        verify(tokenVersionGateway).increment(eq(user.getUserId()));
        verify(refreshTokenGateway).revokeAll(eq(user.getUserId()));
    }

    @Test
    void execute_whenAuthNotFound_throwsAuthNotFoundException() {
        when(authRepository.findById(authId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(AuthNotFoundException.class);

        verify(authRepository, never()).updatePasswordHash(any(), any());
    }

    @Test
    void execute_whenOldPasswordIsIncorrect_throwsInvalidCredentialsException() {
        when(authRepository.findById(authId)).thenReturn(Optional.of(auth));
        when(bcryptPasswordService.matches("OldPass123!", "old_hash")).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(authRepository, never()).updatePasswordHash(any(), any());
    }

    @Test
    void execute_whenNewPasswordIsSameAsOld_throwsSamePasswordException() {
        when(authRepository.findById(authId)).thenReturn(Optional.of(auth));
        when(bcryptPasswordService.matches("OldPass123!", "old_hash")).thenReturn(true);
        when(bcryptPasswordService.matches("NewPass123!", "old_hash")).thenReturn(true);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(SamePasswordException.class);

        verify(authRepository, never()).updatePasswordHash(any(), any());
    }
}
