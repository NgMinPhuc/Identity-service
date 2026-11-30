package com.nmin.Identity_service.api.grpc.auth;

import com.nmin.Identity_service.api.grpc.TestClientIp;
import com.nmin.identity.grpc.AuthServiceGrpc;
import com.nmin.identity.grpc.ChangePasswordRequest;
import com.nmin.identity.grpc.ChangePasswordResponse;
import com.nmin.identity.grpc.LoginRequest;
import com.nmin.identity.grpc.LoginResponse;
import com.nmin.identity.grpc.LogoutRequest;
import com.nmin.identity.grpc.LogoutResponse;
import com.nmin.identity.grpc.RefreshTokenRequest;
import com.nmin.identity.grpc.RefreshTokenResponse;
import com.nmin.identity.grpc.RegisterRequest;
import com.nmin.identity.grpc.RegisterResponse;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@AutoConfigureTestGrpcTransport
@ActiveProfiles("test")
class AuthGrpcServiceTest {

    @Autowired
    org.springframework.grpc.client.GrpcChannelFactory channelFactory;

    AuthServiceGrpc.AuthServiceBlockingStub stub;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        stub = AuthServiceGrpc.newBlockingStub(channelFactory.createChannel("test"))
                .withInterceptors(TestClientIp.unique());
    }

    // ----------------------------------------------------------------
    // helpers
    // ----------------------------------------------------------------

    private String uniqueEmail() {
        return "test-" + UUID.randomUUID() + "@example.com";
    }

    private RegisterResponse doRegister(String email) {
        RegisterRequest request = RegisterRequest.newBuilder()
                .setEmail(email)
                .setPassword("SecurePass1!")
                .setUsername("user_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8))
                .setFullName("Test User")
                .build();
        return stub.register(request);
    }

    private LoginResponse doLogin(String email, String password) {
        LoginRequest request = LoginRequest.newBuilder()
                .setEmail(email)
                .setPassword(password)
                .build();
        return stub.login(request);
    }

    // ================================================================
    // Register
    // ================================================================

    @Nested
    class RegisterTests {

        @Test
        void register_withValidRequest_returnsAuthIdAndEmail() {
            String email = uniqueEmail();

            RegisterResponse response = doRegister(email);

            assertThat(response.getAuthId()).isNotEmpty();
            assertThat(response.getEmail()).isEqualTo(email);
            assertThat(response.getMessage()).isNotBlank();
        }

        @Test
        void register_withDuplicateEmail_throwsStatusAlreadyExists() {
            String email = uniqueEmail();
            doRegister(email); // first registration succeeds

            RegisterRequest duplicateRequest = RegisterRequest.newBuilder()
                    .setEmail(email)
                    .setPassword("SecurePass1!")
                    .setUsername("user_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8))
                    .setFullName("Duplicate User")
                    .build();

            assertThatThrownBy(() -> stub.register(duplicateRequest))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.ALREADY_EXISTS));
        }

        @Test
        void register_withInvalidEmailFormat_throwsStatusInvalidArgument() {
            RegisterRequest request = RegisterRequest.newBuilder()
                    .setEmail("not-an-email")
                    .setPassword("SecurePass1!")
                    .setUsername("valid_user")
                    .setFullName("Test User")
                    .build();

            assertThatThrownBy(() -> stub.register(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
        }

        @Test
        void register_withShortPassword_throwsStatusInvalidArgument() {
            RegisterRequest request = RegisterRequest.newBuilder()
                    .setEmail(uniqueEmail())
                    .setPassword("short")
                    .setUsername("valid_user")
                    .setFullName("Test User")
                    .build();

            assertThatThrownBy(() -> stub.register(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
        }
    }

    // ================================================================
    // Login
    // ================================================================

    @Nested
    class LoginTests {

        @Test
        void login_withValidCredentials_returnsTokens() {
            String email = uniqueEmail();
            doRegister(email);

            LoginResponse response = doLogin(email, "SecurePass1!");

            assertThat(response.getAccessToken()).isNotEmpty();
            assertThat(response.getRefreshToken()).isNotEmpty();
            assertThat(response.getTokenType()).isEqualTo("Bearer");
            assertThat(response.getExpiresIn()).isEqualTo(900L);
            assertThat(response.getUser().getUserId()).isNotEmpty();
        }

        @Test
        void login_withWrongPassword_throwsStatusUnauthenticated() {
            String email = uniqueEmail();
            doRegister(email);

            LoginRequest request = LoginRequest.newBuilder()
                    .setEmail(email)
                    .setPassword("WrongPassword99!")
                    .build();

            assertThatThrownBy(() -> stub.login(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.UNAUTHENTICATED));
        }

        @Test
        void login_withNonExistentEmail_throwsStatusUnauthenticated() {
            LoginRequest request = LoginRequest.newBuilder()
                    .setEmail("ghost-" + UUID.randomUUID() + "@example.com")
                    .setPassword("AnyPassword1!")
                    .build();

            assertThatThrownBy(() -> stub.login(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.UNAUTHENTICATED));
        }
    }

    // ================================================================
    // Logout
    // ================================================================

    @Nested
    class LogoutTests {

        @Test
        void logout_withValidTokens_returnsSuccessMessage() {
            String email = uniqueEmail();
            doRegister(email);
            LoginResponse loginResponse = doLogin(email, "SecurePass1!");

            LogoutRequest request = LogoutRequest.newBuilder()
                    .setAccessToken(loginResponse.getAccessToken())
                    .setRefreshToken(loginResponse.getRefreshToken())
                    .build();

            LogoutResponse response = stub.logout(request);

            assertThat(response.getMessage()).isNotEmpty();
        }

        @Test
        void logout_withInvalidAccessToken_throwsStatusUnauthenticated() {
            LogoutRequest request = LogoutRequest.newBuilder()
                    .setAccessToken("fake-access-token")
                    .setRefreshToken("fake-refresh-token")
                    .build();

            assertThatThrownBy(() -> stub.logout(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.UNAUTHENTICATED));
        }

        @Test
        void logout_withBlankAccessToken_throwsStatusInvalidArgument() {
            LogoutRequest request = LogoutRequest.newBuilder()
                    .setAccessToken("")
                    .setRefreshToken("some-refresh-token")
                    .build();

            assertThatThrownBy(() -> stub.logout(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
        }
    }

    // ================================================================
    // RefreshToken
    // ================================================================

    @Nested
    class RefreshTokenTests {

        @Test
        void refreshToken_withValidToken_returnsNewTokenPair() {
            String email = uniqueEmail();
            doRegister(email);
            LoginResponse loginResponse = doLogin(email, "SecurePass1!");

            RefreshTokenRequest request = RefreshTokenRequest.newBuilder()
                    .setRefreshToken(loginResponse.getRefreshToken())
                    .build();

            RefreshTokenResponse response = stub.refreshToken(request);

            assertThat(response.getAccessToken()).isNotEmpty();
            assertThat(response.getRefreshToken()).isNotEmpty();
            assertThat(response.getExpiresIn()).isEqualTo(900L);
            // New tokens must differ from originals (mandatory rotation)
            assertThat(response.getAccessToken()).isNotEqualTo(loginResponse.getAccessToken());
            assertThat(response.getRefreshToken()).isNotEqualTo(loginResponse.getRefreshToken());
        }

        @Test
        void refreshToken_withInvalidToken_throwsStatusUnauthenticated() {
            RefreshTokenRequest request = RefreshTokenRequest.newBuilder()
                    .setRefreshToken("not-a-real-token")
                    .build();

            assertThatThrownBy(() -> stub.refreshToken(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.UNAUTHENTICATED));
        }

        @Test
        void refreshToken_withAccessTokenInsteadOfRefreshToken_throwsStatusUnauthenticated() {
            String email = uniqueEmail();
            doRegister(email);
            LoginResponse loginResponse = doLogin(email, "SecurePass1!");

            // Submit the ACCESS token to the refresh endpoint — must be rejected
            RefreshTokenRequest request = RefreshTokenRequest.newBuilder()
                    .setRefreshToken(loginResponse.getAccessToken())
                    .build();

            assertThatThrownBy(() -> stub.refreshToken(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.UNAUTHENTICATED));
        }

        @Test
        void refreshToken_reuseAfterRotation_throwsStatusUnauthenticated() {
            String email = uniqueEmail();
            doRegister(email);
            LoginResponse loginResponse = doLogin(email, "SecurePass1!");

            String originalRefreshToken = loginResponse.getRefreshToken();

            // First refresh — consumes original token and issues new one
            RefreshTokenRequest firstRequest = RefreshTokenRequest.newBuilder()
                    .setRefreshToken(originalRefreshToken)
                    .build();
            stub.refreshToken(firstRequest);

            // Second refresh using the already-consumed token — must be rejected
            RefreshTokenRequest reuseRequest = RefreshTokenRequest.newBuilder()
                    .setRefreshToken(originalRefreshToken)
                    .build();

            assertThatThrownBy(() -> stub.refreshToken(reuseRequest))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.UNAUTHENTICATED));
        }
    }

    // ================================================================
    // ChangePassword
    // ================================================================

    // NOTE: These tests require the SecurityContext to carry an authenticated userId UUID,
    // which is normally set by JwtAuthInterceptor from a JWT access token. In the in-process
    // test transport there is no token flow, so SecurityContextHolder holds an anonymous
    // principal — the mapper rejects it with INVALID_ARGUMENT before the use case is reached.
    // Enable these tests once a test SecurityContext helper or gRPC metadata fixture is in place.
    @Nested
    @org.junit.jupiter.api.Disabled("Requires SecurityContext with authenticated userId — use gRPC metadata fixture once available")
    class ChangePasswordTests {

        private static final String REGISTERED_PASSWORD = "SecurePass1!";

        @Test
        void changePassword_withValidOldPassword_returnsSuccessMessage() {
            String email = uniqueEmail();
            doRegister(email);
            LoginResponse login = doLogin(email, REGISTERED_PASSWORD);

            ChangePasswordResponse response = stub.changePassword(
                    ChangePasswordRequest.newBuilder()
                            .setOldPassword(REGISTERED_PASSWORD)
                            .setNewPassword("NewSecurePass1!")
                            .build());

            assertThat(response.getMessage()).isEqualTo("Password changed successfully");
        }

        @Test
        void changePassword_withSamePassword_throwsStatusInvalidArgument() {
            String email = uniqueEmail();
            doRegister(email);
            LoginResponse login = doLogin(email, REGISTERED_PASSWORD);

            assertThatThrownBy(() -> stub.changePassword(
                    ChangePasswordRequest.newBuilder()
                            .setOldPassword(REGISTERED_PASSWORD)
                            .setNewPassword(REGISTERED_PASSWORD)
                            .build()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
        }

        @Test
        void changePassword_withWrongOldPassword_throwsStatusUnauthenticated() {
            String email = uniqueEmail();
            doRegister(email);
            LoginResponse login = doLogin(email, REGISTERED_PASSWORD);

            assertThatThrownBy(() -> stub.changePassword(
                    ChangePasswordRequest.newBuilder()
                            .setOldPassword("WrongPassword1!")
                            .setNewPassword("NewSecurePass1!")
                            .build()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.UNAUTHENTICATED));
        }
    }
}
