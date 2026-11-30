package com.nmin.Identity_service.application.auth;

import com.nmin.Identity_service.application.auth.command.LogoutCommand;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.usecase.LogoutUseCase;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.infrastructure.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LogoutUseCaseTest {

    @Mock
    JwtService jwtService;

    @Mock
    RefreshTokenGateway refreshTokenGateway;

    LogoutUseCase useCase;

    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        useCase = new LogoutUseCase(jwtService, refreshTokenGateway);
    }

    @Test
    void execute_withValidTokens_revokesThePresentedRefreshTokenForTheCaller() {
        when(jwtService.validateAndExtractClaims("valid-access-token"))
                .thenReturn(Map.of("jti", "access-jti", "sub", UUID.randomUUID().toString(), "userId", userId.toString()));

        assertThatCode(() -> useCase.execute(new LogoutCommand("valid-access-token", "valid-refresh-token")))
                .doesNotThrowAnyException();

        verify(refreshTokenGateway).revoke("valid-refresh-token", userId);
    }

    @Test
    void execute_withExpiredAccessToken_stillRevokesRefreshToken() {
        when(jwtService.validateAndExtractClaims("expired-access-token"))
                .thenThrow(new com.nmin.Identity_service.domain.auth.exception.TokenExpiredException());
        when(jwtService.parseClaimsIgnoreExpiry("expired-access-token"))
                .thenReturn(Map.of("jti", "access-jti", "sub", UUID.randomUUID().toString(), "userId", userId.toString()));

        assertThatCode(() -> useCase.execute(new LogoutCommand("expired-access-token", "valid-refresh-token")))
                .doesNotThrowAnyException();

        verify(refreshTokenGateway).revoke("valid-refresh-token", userId);
    }

    @Test
    void execute_whenRefreshTokenBelongsToSomeoneElse_propagatesInvalidToken() {
        when(jwtService.validateAndExtractClaims("access-token-owner-1"))
                .thenReturn(Map.of("jti", "access-jti", "sub", UUID.randomUUID().toString(), "userId", userId.toString()));
        org.mockito.Mockito.doThrow(new InvalidTokenException("Token ownership mismatch"))
                .when(refreshTokenGateway).revoke("refresh-token-owner-2", userId);

        assertThatThrownBy(() -> useCase.execute(new LogoutCommand("access-token-owner-1", "refresh-token-owner-2")))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void execute_withMalformedUserIdClaim_throwsInvalidTokenAndRevokesNothing() {
        when(jwtService.validateAndExtractClaims("access-token"))
                .thenReturn(Map.of("jti", "access-jti", "sub", UUID.randomUUID().toString(), "userId", "not-a-uuid"));

        assertThatThrownBy(() -> useCase.execute(new LogoutCommand("access-token", "refresh-token")))
                .isInstanceOf(InvalidTokenException.class);

        verifyNoInteractions(refreshTokenGateway);
    }

    @Test
    void execute_withBlankAccessToken_throwsIdentityException() {
        assertThatThrownBy(() -> useCase.execute(new LogoutCommand("", "some-refresh-token")))
                .isInstanceOf(IdentityException.class);

        verify(jwtService, never()).validateAndExtractClaims(any());
        verifyNoInteractions(refreshTokenGateway);
    }

    @Test
    void execute_withBlankRefreshToken_throwsIdentityException() {
        assertThatThrownBy(() -> useCase.execute(new LogoutCommand("some-access-token", "")))
                .isInstanceOf(IdentityException.class);

        verify(jwtService, never()).validateAndExtractClaims(any());
    }

    @Test
    void execute_withNullAccessToken_throwsIdentityException() {
        assertThatThrownBy(() -> useCase.execute(new LogoutCommand(null, "some-refresh-token")))
                .isInstanceOf(IdentityException.class);

        verify(jwtService, never()).validateAndExtractClaims(any());
    }
}
