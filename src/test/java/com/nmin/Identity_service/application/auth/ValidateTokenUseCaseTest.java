package com.nmin.Identity_service.application.auth;

import com.nmin.Identity_service.application.auth.gateway.TokenGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.application.auth.result.ValidatedToken;
import com.nmin.Identity_service.application.auth.usecase.ValidateTokenUseCase;
import com.nmin.Identity_service.domain.auth.exception.AccountSuspendedException;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.auth.exception.TokenExpiredException;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ValidateTokenUseCaseTest {

    private static final String TOKEN = "access-token";

    @Mock
    TokenGateway tokenGateway;

    @Mock
    TokenVersionGateway tokenVersionGateway;

    @Mock
    UserRepository userRepository;

    ValidateTokenUseCase useCase;

    private final UUID authId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private User user;
    private Map<String, Object> claims;

    @BeforeEach
    void setUp() {
        useCase = new ValidateTokenUseCase(tokenGateway, tokenVersionGateway, userRepository);

        user = User.create(authId, "user@example.com", "user123", "Test User");
        user.setUserId(userId);

        claims = new HashMap<>();
        claims.put("jti", "jti-1");
        claims.put("sub", authId.toString());
        claims.put("userId", userId.toString());
        claims.put("email", "user@example.com");
        claims.put("username", "user123");
        claims.put("roles", List.of("USER"));
        claims.put("permissions", List.of("user:read_profile"));
        claims.put("tv", 3L);
        claims.put("exp", 1_900_000_000L);
    }

    @Test
    void execute_withValidToken_returnsIdentityClaims() {
        when(tokenGateway.validateAndExtractClaims(TOKEN)).thenReturn(claims);
        when(tokenVersionGateway.current(userId)).thenReturn(3L);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        ValidatedToken result = useCase.execute(TOKEN);

        assertThat(result.authId()).isEqualTo(authId);
        assertThat(result.userId()).isEqualTo(userId);
        assertThat(result.email()).isEqualTo("user@example.com");
        assertThat(result.username()).isEqualTo("user123");
        assertThat(result.roles()).containsExactly("USER");
        assertThat(result.permissions()).containsExactly("user:read_profile");
        assertThat(result.expiresAt()).isEqualTo(1_900_000_000L);
    }

    @Test
    void execute_withBlankToken_throwsInvalidTokenWithoutTouchingStores() {
        assertThatThrownBy(() -> useCase.execute("  "))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessage("Token is required");

        verifyNoInteractions(tokenGateway, tokenVersionGateway, userRepository);
    }

    @Test
    void execute_withExpiredToken_propagatesTokenExpired() {
        when(tokenGateway.validateAndExtractClaims(TOKEN)).thenThrow(new TokenExpiredException());

        assertThatThrownBy(() -> useCase.execute(TOKEN)).isInstanceOf(TokenExpiredException.class);

        verifyNoInteractions(tokenVersionGateway, userRepository);
    }

    @Test
    void execute_withRefreshToken_throwsInvalidToken() {
        claims.put("type", "refresh");
        when(tokenGateway.validateAndExtractClaims(TOKEN)).thenReturn(claims);

        assertThatThrownBy(() -> useCase.execute(TOKEN))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessage("Expected an access token");

        verifyNoInteractions(tokenVersionGateway, userRepository);
    }

    @Test
    void execute_withStaleTokenVersion_throwsSuperseded() {
        when(tokenGateway.validateAndExtractClaims(TOKEN)).thenReturn(claims);
        when(tokenVersionGateway.current(userId)).thenReturn(4L);

        assertThatThrownBy(() -> useCase.execute(TOKEN))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessage("Token has been superseded");

        verifyNoInteractions(userRepository);
    }

    @Test
    void execute_whenUserNoLongerExists_throwsInvalidToken() {
        when(tokenGateway.validateAndExtractClaims(TOKEN)).thenReturn(claims);
        when(tokenVersionGateway.current(userId)).thenReturn(3L);
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(TOKEN)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void execute_whenUserIsBanned_throwsAccountSuspended() {
        user.setStatus("BANNED");
        when(tokenGateway.validateAndExtractClaims(TOKEN)).thenReturn(claims);
        when(tokenVersionGateway.current(userId)).thenReturn(3L);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> useCase.execute(TOKEN)).isInstanceOf(AccountSuspendedException.class);
    }

    @Test
    void execute_withMalformedClaims_throwsInvalidToken() {
        claims.put("userId", "not-a-uuid");
        when(tokenGateway.validateAndExtractClaims(TOKEN)).thenReturn(claims);

        assertThatThrownBy(() -> useCase.execute(TOKEN))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessage("Malformed token claims");
    }

    @Test
    void execute_withMissingVersionClaim_throwsInvalidToken() {
        claims.remove("tv");
        when(tokenGateway.validateAndExtractClaims(TOKEN)).thenReturn(claims);

        assertThatThrownBy(() -> useCase.execute(TOKEN)).isInstanceOf(InvalidTokenException.class);
    }
}
