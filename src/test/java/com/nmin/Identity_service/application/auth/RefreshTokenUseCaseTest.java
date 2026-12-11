package com.nmin.Identity_service.application.auth;

import com.nmin.Identity_service.application.auth.command.RefreshTokenCommand;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway.RotatedRefreshToken;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.application.auth.result.TokenResult;
import com.nmin.Identity_service.application.auth.usecase.RefreshTokenUseCase;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.exception.AccountSuspendedException;
import com.nmin.Identity_service.domain.auth.exception.AuthNotFoundException;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.auth.exception.TokenExpiredException;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import com.nmin.Identity_service.infrastructure.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenUseCaseTest {

    @Mock
    AuthRepository authRepository;

    @Mock
    UserRepository userRepository;

    @Mock
    JwtService jwtService;

    @Mock
    RefreshTokenGateway refreshTokenGateway;

    @Mock
    TokenVersionGateway tokenVersionGateway;

    RefreshTokenUseCase useCase;

    private final UUID authId = UUID.randomUUID();
    private Auth auth;
    private User user;

    @BeforeEach
    void setUp() {
        useCase = new RefreshTokenUseCase(
                authRepository, userRepository, jwtService, refreshTokenGateway, tokenVersionGateway);

        auth = Auth.create("user@example.com", "bcrypt_hash", "LOCAL", List.of());
        auth.setAuthId(authId);

        user = User.create(authId, "user@example.com", "user123", "Test User");
    }

    @Test
    void execute_withValidRefreshToken_rotatesAndReturnsNewTokenPair() {
        when(refreshTokenGateway.rotate("valid-refresh-token"))
                .thenReturn(new RotatedRefreshToken(user.getUserId(), "new-refresh"));
        when(userRepository.findById(user.getUserId())).thenReturn(Optional.of(user));
        when(authRepository.findById(authId)).thenReturn(Optional.of(auth));
        when(authRepository.findRoleNamesByAuthId(authId)).thenReturn(List.of("USER"));
        when(authRepository.findPermissionNamesByAuthId(authId)).thenReturn(Collections.emptyList());
        when(tokenVersionGateway.current(user.getUserId())).thenReturn(2L);
        when(jwtService.generateAccessToken(any(), any(), anyString(), any(), any(), any(long.class)))
                .thenReturn("new-access");

        TokenResult result = useCase.execute(new RefreshTokenCommand("valid-refresh-token"));

        assertThat(result.accessToken()).isEqualTo("new-access");
        assertThat(result.refreshToken()).isEqualTo("new-refresh");
        assertThat(result.expiresIn()).isEqualTo(900L);
        verify(jwtService).generateAccessToken(auth, user.getUserId(), "user123", List.of("USER"), List.of(), 2L);
    }

    @Test
    void execute_withReusedToken_propagatesInvalidTokenAndIssuesNothing() {
        // the gateway revokes the whole family when it sees a revoked token (covered in JpaRefreshTokenGatewayTest)
        when(refreshTokenGateway.rotate("already-revoked-token"))
                .thenThrow(new InvalidTokenException("Token already used or revoked"));

        assertThatThrownBy(() -> useCase.execute(new RefreshTokenCommand("already-revoked-token")))
                .isInstanceOf(InvalidTokenException.class);

        verify(userRepository, never()).findById(any());
        verify(jwtService, never()).generateAccessToken(any(), any(), any(), any(), any(), any(long.class));
    }

    @Test
    void execute_withExpiredRefreshToken_throwsTokenExpired() {
        when(refreshTokenGateway.rotate("expired-token")).thenThrow(new TokenExpiredException());

        assertThatThrownBy(() -> useCase.execute(new RefreshTokenCommand("expired-token")))
                .isInstanceOf(TokenExpiredException.class);

        verify(jwtService, never()).generateAccessToken(any(), any(), any(), any(), any(), any(long.class));
    }

    @Test
    void execute_withNonExistentAuth_throwsAuthNotFoundException() {
        when(refreshTokenGateway.rotate("orphan-refresh-token"))
                .thenReturn(new RotatedRefreshToken(user.getUserId(), "new-refresh"));
        when(userRepository.findById(user.getUserId())).thenReturn(Optional.of(user));
        when(authRepository.findById(authId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new RefreshTokenCommand("orphan-refresh-token")))
                .isInstanceOf(AuthNotFoundException.class);

        verify(jwtService, never()).generateAccessToken(any(), any(), any(), any(), any(), any(long.class));
    }

    @Test
    void execute_whenUserNoLongerExists_throwsInvalidToken() {
        UUID ghostUserId = UUID.randomUUID();
        when(refreshTokenGateway.rotate("token")).thenReturn(new RotatedRefreshToken(ghostUserId, "new-refresh"));
        when(userRepository.findById(ghostUserId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new RefreshTokenCommand("token")))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void execute_withBlankRefreshToken_throwsIdentityException() {
        assertThatThrownBy(() -> useCase.execute(new RefreshTokenCommand("   ")))
                .isInstanceOf(IdentityException.class);

        verify(refreshTokenGateway, never()).rotate(any());
    }

    @Test
    void execute_withNullRefreshToken_throwsIdentityException() {
        assertThatThrownBy(() -> useCase.execute(new RefreshTokenCommand(null)))
                .isInstanceOf(IdentityException.class);

        verify(refreshTokenGateway, never()).rotate(any());
    }

    @Test
    void execute_whenUserIsNotActive_throwsAccountSuspendedAndIssuesNoAccessToken() {
        user.setStatus("BANNED");
        when(refreshTokenGateway.rotate("valid-refresh-token"))
                .thenReturn(new RotatedRefreshToken(user.getUserId(), "new-refresh"));
        when(userRepository.findById(user.getUserId())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> useCase.execute(new RefreshTokenCommand("valid-refresh-token")))
                .isInstanceOf(AccountSuspendedException.class);

        // the use case transaction rolls the rotation back, so the presented token is not consumed
        verify(jwtService, never()).generateAccessToken(any(), any(), any(), any(), any(), any(long.class));
    }
}
