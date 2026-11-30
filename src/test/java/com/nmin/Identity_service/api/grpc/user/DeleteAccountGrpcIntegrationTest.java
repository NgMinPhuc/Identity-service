package com.nmin.Identity_service.api.grpc.user;

import com.nmin.Identity_service.api.grpc.RbacFixture;
import com.nmin.Identity_service.api.grpc.TestClientIp;
import com.nmin.Identity_service.application.user.gateway.UserPurgeGateway;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.identity.grpc.AuthServiceGrpc;
import com.nmin.identity.grpc.DeleteAccountRequest;
import com.nmin.identity.grpc.DeleteAccountResponse;
import com.nmin.identity.grpc.IdentityServiceGrpc;
import com.nmin.identity.grpc.LoginRequest;
import com.nmin.identity.grpc.LoginResponse;
import com.nmin.identity.grpc.RegisterRequest;
import com.nmin.identity.grpc.UserServiceGrpc;
import com.nmin.identity.grpc.ValidateTokenRequest;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@SpringBootTest
@AutoConfigureTestGrpcTransport
@ActiveProfiles("test")
class DeleteAccountGrpcIntegrationTest {

    @Autowired
    GrpcChannelFactory channelFactory;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    UserPurgeGateway userPurgeGateway;

    AuthServiceGrpc.AuthServiceBlockingStub authStub;
    IdentityServiceGrpc.IdentityServiceBlockingStub identityStub;

    @BeforeEach
    void setUp() {
        var channel = channelFactory.createChannel("test");
        authStub = AuthServiceGrpc.newBlockingStub(channel).withInterceptors(TestClientIp.unique());
        identityStub = IdentityServiceGrpc.newBlockingStub(channel);
        RbacFixture.seed(jdbc);
    }

    private LoginResponse registerAndLogin(String email) {
        String username = "u_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        authStub.register(RegisterRequest.newBuilder()
                .setEmail(email)
                .setPassword("SecurePass1!")
                .setUsername(username)
                .setFullName("Delete Test")
                .build());
        return authStub.login(LoginRequest.newBuilder()
                .setEmail(email)
                .setPassword("SecurePass1!")
                .build());
    }

    @Test
    void deleteAccount_withValidPassword_purgesAndInvalidatesSession() {
        String email = "del-" + UUID.randomUUID() + "@example.com";
        LoginResponse login = registerAndLogin(email);
        UUID userId = UUID.fromString(login.getUser().getUserId());
        doNothing().when(userPurgeGateway).purgeInterviewAndCv(userId);

        var userStub = UserServiceGrpc.newBlockingStub(channelFactory.createChannel("test"))
                .withInterceptors(TestClientIp.bearer(login.getAccessToken()));

        DeleteAccountResponse resp = userStub.deleteAccount(
                DeleteAccountRequest.newBuilder().setPassword("SecurePass1!").build());

        assertThat(resp.getMessage()).isNotBlank();
        verify(userPurgeGateway).purgeInterviewAndCv(userId);

        // Token is immediately invalid after deletion
        assertThat(identityStub.validateToken(
                ValidateTokenRequest.newBuilder().setToken(login.getAccessToken()).build()).getValid()).isFalse();

        // Subsequent login fails
        assertThatThrownBy(() -> authStub.login(LoginRequest.newBuilder()
                .setEmail(email)
                .setPassword("SecurePass1!")
                .build()))
                .isInstanceOf(StatusRuntimeException.class)
                .extracting(e -> ((StatusRuntimeException) e).getStatus().getCode())
                .isEqualTo(Status.Code.UNAUTHENTICATED);
    }

    @Test
    void deleteAccount_whenDownstreamUnavailable_returnsUnavailableAndAllowsRetry() {
        String email = "del-retry-" + UUID.randomUUID() + "@example.com";
        LoginResponse login = registerAndLogin(email);
        UUID userId = UUID.fromString(login.getUser().getUserId());

        doThrow(new IdentityException(UserErrorCode.DOWNSTREAM_UNAVAILABLE, "Interview down"))
                .doNothing()
                .when(userPurgeGateway).purgeInterviewAndCv(any());

        var userStub = UserServiceGrpc.newBlockingStub(channelFactory.createChannel("test"))
                .withInterceptors(TestClientIp.bearer(login.getAccessToken()));

        assertThatThrownBy(() -> userStub.deleteAccount(
                DeleteAccountRequest.newBuilder().setPassword("SecurePass1!").build()))
                .isInstanceOf(StatusRuntimeException.class)
                .extracting(e -> ((StatusRuntimeException) e).getStatus().getCode())
                .isEqualTo(Status.Code.UNAVAILABLE);

        // Retry succeeds once downstream recovers
        DeleteAccountResponse retryResp = userStub.deleteAccount(
                DeleteAccountRequest.newBuilder().setPassword("SecurePass1!").build());
        assertThat(retryResp.getMessage()).isNotBlank();
        verify(userPurgeGateway, org.mockito.Mockito.times(2)).purgeInterviewAndCv(userId);
    }
}
