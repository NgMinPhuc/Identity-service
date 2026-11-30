package com.nmin.Identity_service.api.grpc.identity;

import com.nmin.Identity_service.application.auth.result.ValidatedToken;
import com.nmin.Identity_service.application.auth.usecase.GetJwksUseCase;
import com.nmin.Identity_service.application.auth.usecase.IssueServiceTokenUseCase;
import com.nmin.Identity_service.application.auth.usecase.ValidateTokenUseCase;
import com.nmin.Identity_service.application.user.usecase.GetUserInfoUseCase;
import com.nmin.Identity_service.domain.auth.exception.AccountSuspendedException;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.auth.exception.TokenExpiredException;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.identity.grpc.GetJwksRequest;
import com.nmin.identity.grpc.GetJwksResponse;
import com.nmin.identity.grpc.GetUserInfoRequest;
import com.nmin.identity.grpc.ValidateTokenRequest;
import com.nmin.identity.grpc.ValidateTokenResponse;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdentityGrpcServiceTest {

    @Mock
    ValidateTokenUseCase validateTokenUseCase;

    @Mock
    GetUserInfoUseCase getUserInfoUseCase;

    @Mock
    GetJwksUseCase getJwksUseCase;

    @Mock
    IssueServiceTokenUseCase issueServiceTokenUseCase;

    @Mock
    StreamObserver<ValidateTokenResponse> observer;

    IdentityGrpcService service;

    @BeforeEach
    void setUp() {
        service = new IdentityGrpcService(
                validateTokenUseCase, getUserInfoUseCase, getJwksUseCase, issueServiceTokenUseCase, new IdentityGrpcMapper());
    }

    private ValidateTokenResponse validate(String token) {
        service.validateToken(ValidateTokenRequest.newBuilder().setToken(token).build(), observer);
        ArgumentCaptor<ValidateTokenResponse> captor = ArgumentCaptor.forClass(ValidateTokenResponse.class);
        verify(observer).onNext(captor.capture());
        verify(observer).onCompleted();
        return captor.getValue();
    }

    @Test
    void validateToken_withValidToken_returnsIdentityAndExpiry() {
        UUID userId = UUID.randomUUID();
        when(validateTokenUseCase.execute("t")).thenReturn(new ValidatedToken(
                UUID.randomUUID(), userId, "u@x.com", "user1", List.of("USER"), List.of("user:read_profile"), 1_900_000_000L));

        ValidateTokenResponse response = validate("t");

        assertThat(response.getValid()).isTrue();
        assertThat(response.getUserId()).isEqualTo(userId.toString());
        assertThat(response.getRolesList()).containsExactly("USER");
        assertThat(response.getPermissionsList()).containsExactly("user:read_profile");
        assertThat(response.getExpiresAt()).isEqualTo(1_900_000_000L);
    }

    @Test
    void validateToken_whenExpired_returnsInvalidWithExpiredReason() {
        when(validateTokenUseCase.execute("t")).thenThrow(new TokenExpiredException());

        ValidateTokenResponse response = validate("t");

        assertThat(response.getValid()).isFalse();
        assertThat(response.getErrorMessage()).isEqualTo("Token has expired");
    }

    @Test
    void validateToken_whenRevoked_returnsInvalidWithUseCaseReason() {
        when(validateTokenUseCase.execute("t")).thenThrow(new InvalidTokenException("Token has been revoked"));

        ValidateTokenResponse response = validate("t");

        assertThat(response.getValid()).isFalse();
        assertThat(response.getErrorMessage()).isEqualTo("Token has been revoked");
    }

    @Test
    void validateToken_whenAccountSuspended_returnsInvalid() {
        when(validateTokenUseCase.execute("t")).thenThrow(new AccountSuspendedException());

        assertThat(validate("t").getValid()).isFalse();
    }

    @Test
    void validateToken_whenStoreFails_failsClosedWithGenericReason() {
        when(validateTokenUseCase.execute("t")).thenThrow(new IllegalStateException("redis down"));

        ValidateTokenResponse response = validate("t");

        assertThat(response.getValid()).isFalse();
        assertThat(response.getErrorMessage()).isEqualTo("Token validation failed");
    }

    @Test
    void getUserInfo_withMalformedUserId_throwsValidationErrorForExceptionHandler() {
        GetUserInfoRequest request = GetUserInfoRequest.newBuilder().setUserId("nope").build();

        assertThatThrownBy(() -> service.getUserInfo(request, null))
                .isInstanceOfSatisfying(IdentityException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.VALIDATION_FAILED));
    }

    @Test
    @SuppressWarnings("unchecked")
    void getJwks_returnsThePublicJwkSetFromTheUseCase() {
        StreamObserver<GetJwksResponse> jwksObserver = org.mockito.Mockito.mock(StreamObserver.class);
        when(getJwksUseCase.execute()).thenReturn("{\"keys\":[]}");

        service.getJwks(GetJwksRequest.getDefaultInstance(), jwksObserver);

        ArgumentCaptor<GetJwksResponse> captor = ArgumentCaptor.forClass(GetJwksResponse.class);
        verify(jwksObserver).onNext(captor.capture());
        assertThat(captor.getValue().getJwksJson()).isEqualTo("{\"keys\":[]}");
        verify(jwksObserver).onCompleted();
    }
}
