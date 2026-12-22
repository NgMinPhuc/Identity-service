package com.nmin.Identity_service.application.auth;

import com.nmin.Identity_service.application.auth.command.LoginCommand;
import com.nmin.Identity_service.application.auth.gateway.LoginRateLimiter;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.application.auth.result.LoginResult;
import com.nmin.Identity_service.application.auth.usecase.LoginUseCase;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.exception.AccountSuspendedException;
import com.nmin.Identity_service.domain.auth.exception.InvalidCredentialsException;
import com.nmin.Identity_service.domain.auth.exception.RateLimitExceededException;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import com.nmin.Identity_service.infrastructure.security.BcryptPasswordService;
import com.nmin.Identity_service.infrastructure.security.JwtService;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoginUseCaseTest {

    @Mock
    AuthRepository authRepository;

    @Mock
    UserRepository userRepository;

    @Mock
    BcryptPasswordService bcryptPasswordService;

    @Mock
    JwtService jwtService;

    @Mock
    RefreshTokenGateway refreshTokenGateway;

    @Mock
    TokenVersionGateway tokenVersionGateway;

    @Mock
    LoginRateLimiter loginRateLimiter;

    LoginUseCase useCase;

    private final UUID authId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private Auth auth;
    private User user;

    @BeforeEach
    void setUp() {
        useCase = new LoginUseCase(
                authRepository, userRepository, bcryptPasswordService, jwtService,
                refreshTokenGateway, tokenVersionGateway, loginRateLimiter);

        auth = Auth.create("user@example.com", "bcrypt_hash", "LOCAL", List.of());
        auth.setAuthId(authId);

        user = User.create(authId, "user@example.com", "user123", "Test User");
    }

    @Test
    void execute_withValidCredentials_returnsTokenPair() {
        LoginCommand command = new LoginCommand("user@example.com", "correctPass");

        when(loginRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(authRepository.findByEmail("user@example.com")).thenReturn(Optional.of(auth));
        when(bcryptPasswordService.matches("correctPass", "bcrypt_hash")).thenReturn(true);
        when(userRepository.findByAuthId(authId)).thenReturn(Optional.of(user));
        doNothing().when(authRepository).updateLastLoginAt(eq(authId), any());
        when(authRepository.findRoleNamesByAuthId(authId)).thenReturn(List.of("USER"));
        when(authRepository.findPermissionNamesByAuthId(authId)).thenReturn(List.of());
        when(tokenVersionGateway.current(user.getUserId())).thenReturn(0L);
        when(jwtService.generateAccessToken(any(), any(), anyString(), any(), any(), any(long.class)))
                .thenReturn("access-token");
        when(refreshTokenGateway.issue(user.getUserId())).thenReturn("refresh-token");

        LoginResult result = useCase.execute(command);

        assertThat(result.accessToken()).isEqualTo("access-token");
        assertThat(result.refreshToken()).isEqualTo("refresh-token");
        assertThat(result.userId()).isEqualTo(user.getUserId());
        assertThat(result.tokenType()).isEqualTo("Bearer");
        assertThat(result.expiresIn()).isEqualTo(900L);

        verify(refreshTokenGateway).issue(user.getUserId());
    }

    @Test
    void execute_withInvalidPassword_throwsInvalidCredentialsException() {
        LoginCommand command = new LoginCommand("user@example.com", "wrongPass");

        when(loginRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(authRepository.findByEmail("user@example.com")).thenReturn(Optional.of(auth));
        when(bcryptPasswordService.matches("wrongPass", "bcrypt_hash")).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(jwtService, never()).generateAccessToken(any(), any(), any(), any(), any(), any(long.class));
        // wrong password must not reveal whether the account is suspended
        verify(userRepository, never()).findByAuthId(any());
    }

    @Test
    void execute_withNonExistentEmail_throwsInvalidCredentialsException() {
        LoginCommand command = new LoginCommand("unknown@example.com", "anyPass1");

        when(loginRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(authRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(InvalidCredentialsException.class);

        // an unknown email still pays for one bcrypt check so timing does not reveal it
        verify(bcryptPasswordService).matches(eq("anyPass1"), startsWith("$2a$12$"));
    }

    @Test
    void execute_whenRateLimitExceeded_throwsRateLimitExceededException() {
        LoginCommand command = new LoginCommand("user@example.com", "anyPass1");

        when(loginRateLimiter.tryAcquire(anyString())).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(RateLimitExceededException.class);

        verify(authRepository, never()).findByEmail(any());
        verify(jwtService, never()).generateAccessToken(any(), any(), any(), any(), any(), any(long.class));
    }

    @Test
    void execute_withBlankEmail_throwsIdentityException() {
        LoginCommand command = new LoginCommand("", "anyPass1");

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class);

        verify(loginRateLimiter, never()).tryAcquire(any());
        verify(authRepository, never()).findByEmail(any());
    }

    @Test
    void execute_withBlankPassword_throwsIdentityException() {
        LoginCommand command = new LoginCommand("user@example.com", "");

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class);

        verify(loginRateLimiter, never()).tryAcquire(any());
    }

    @Test
    void execute_withMixedCaseAndPaddedEmail_usesNormalisedRateLimitKey() {
        LoginCommand command = new LoginCommand("  User@Example.COM ", "anyPass1");

        when(loginRateLimiter.tryAcquire(anyString())).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(RateLimitExceededException.class);

        verify(loginRateLimiter).tryAcquire(eq("rate:login:user@example.com"));
    }

    @Test
    void execute_withInactiveUser_throwsAccountSuspendedExceptionAfterPasswordCheck() {
        LoginCommand command = new LoginCommand("user@example.com", "correctPass");

        User inactiveUser = User.create(authId, "user@example.com", "user123", "Inactive User");
        inactiveUser.setStatus("SUSPENDED");

        when(loginRateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(authRepository.findByEmail("user@example.com")).thenReturn(Optional.of(auth));
        when(bcryptPasswordService.matches("correctPass", "bcrypt_hash")).thenReturn(true);
        when(userRepository.findByAuthId(authId)).thenReturn(Optional.of(inactiveUser));

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(AccountSuspendedException.class);

        verify(jwtService, never()).generateAccessToken(any(), any(), any(), any(), any(), any(long.class));
        verify(refreshTokenGateway, never()).issue(any());
    }

    @Test
    void execute_withUppercaseEmail_normalisesEmailBeforeLookup() {
        LoginCommand command = new LoginCommand("  USER@EXAMPLE.COM ", "correctPass");

        when(loginRateLimiter.tryAcquire("rate:login:user@example.com")).thenReturn(true);
        when(authRepository.findByEmail("user@example.com")).thenReturn(Optional.of(auth));
        when(bcryptPasswordService.matches("correctPass", "bcrypt_hash")).thenReturn(true);
        when(userRepository.findByAuthId(authId)).thenReturn(Optional.of(user));
        doNothing().when(authRepository).updateLastLoginAt(eq(authId), any());
        when(authRepository.findRoleNamesByAuthId(authId)).thenReturn(List.of("USER"));
        when(authRepository.findPermissionNamesByAuthId(authId)).thenReturn(List.of());
        when(tokenVersionGateway.current(user.getUserId())).thenReturn(0L);
        when(jwtService.generateAccessToken(any(), any(), anyString(), any(), any(), any(long.class)))
                .thenReturn("access-token");
        when(refreshTokenGateway.issue(user.getUserId())).thenReturn("refresh-token");

        LoginResult result = useCase.execute(command);

        verify(authRepository).findByEmail("user@example.com");
        assertThat(result.accessToken()).isEqualTo("access-token");
    }
}
