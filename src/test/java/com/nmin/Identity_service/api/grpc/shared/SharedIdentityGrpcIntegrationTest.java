package com.nmin.Identity_service.api.grpc.shared;

import com.ngminphuc.interview.proto.common.PageRequest;
import com.ngminphuc.interview.proto.common.Role;
import com.ngminphuc.interview.proto.identity.DeleteAccountRequest;
import com.ngminphuc.interview.proto.identity.DeleteAccountResponse;
import com.ngminphuc.interview.proto.identity.DisableUserRequest;
import com.ngminphuc.interview.proto.identity.EnableUserRequest;
import com.ngminphuc.interview.proto.identity.GetJwksRequest;
import com.ngminphuc.interview.proto.identity.GetJwksResponse;
import com.ngminphuc.interview.proto.identity.GetMeRequest;
import com.ngminphuc.interview.proto.identity.IdentityServiceGrpc;
import com.ngminphuc.interview.proto.identity.IssueServiceTokenRequest;
import com.ngminphuc.interview.proto.identity.IssueServiceTokenResponse;
import com.ngminphuc.interview.proto.identity.ListUsersRequest;
import com.ngminphuc.interview.proto.identity.ListUsersResponse;
import com.ngminphuc.interview.proto.identity.LoginRequest;
import com.ngminphuc.interview.proto.identity.LoginResponse;
import com.ngminphuc.interview.proto.identity.LogoutRequest;
import com.ngminphuc.interview.proto.identity.RefreshRequest;
import com.ngminphuc.interview.proto.identity.RefreshResponse;
import com.ngminphuc.interview.proto.identity.RegisterRequest;
import com.ngminphuc.interview.proto.identity.RegisterResponse;
import com.ngminphuc.interview.proto.identity.SetRoleRequest;
import com.ngminphuc.interview.proto.identity.UpdateProfileRequest;
import com.ngminphuc.interview.proto.identity.UserStatus;
import com.nmin.Identity_service.api.grpc.RbacFixture;
import com.nmin.Identity_service.api.grpc.TestClientIp;
import com.nmin.Identity_service.application.user.gateway.UserPurgeGateway;
import com.nmin.Identity_service.infrastructure.security.ServiceClientProperties;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;

@SpringBootTest
@AutoConfigureTestGrpcTransport
@ActiveProfiles("test")
class SharedIdentityGrpcIntegrationTest {

    @Autowired
    GrpcChannelFactory channelFactory;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    ServiceClientProperties serviceClientProperties;

    @MockitoBean
    UserPurgeGateway userPurgeGateway;

    IdentityServiceGrpc.IdentityServiceBlockingStub publicStub;

    @BeforeEach
    void setUp() {
        publicStub = stubWithIp();
        RbacFixture.seed(jdbc);
        jdbc.update("INSERT INTO role (role_id, name, description, is_system, version, created_at, updated_at) "
                + "SELECT '00000000-0000-0000-0000-000000000003', 'SERVICE', 'Service role', TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP "
                + "WHERE NOT EXISTS (SELECT 1 FROM role WHERE name = 'SERVICE')");
    }

    private IdentityServiceGrpc.IdentityServiceBlockingStub stubWithIp() {
        return IdentityServiceGrpc.newBlockingStub(channelFactory.createChannel("test"))
                .withInterceptors(TestClientIp.unique());
    }

    private IdentityServiceGrpc.IdentityServiceBlockingStub stubWithToken(String accessToken) {
        return IdentityServiceGrpc.newBlockingStub(channelFactory.createChannel("test"))
                .withInterceptors(TestClientIp.bearer(accessToken));
    }

    private RegisterResponse registerCandidate(String email, String displayName) {
        return publicStub.register(RegisterRequest.newBuilder()
                .setEmail(email)
                .setPassword("SecurePass1!")
                .setDisplayName(displayName)
                .build());
    }

    private LoginResponse registerAdmin(String email) {
        registerCandidate(email, "Admin User");
        RbacFixture.makeAdmin(jdbc, email);
        return publicStub.login(LoginRequest.newBuilder()
                .setEmail(email)
                .setPassword("SecurePass1!")
                .build());
    }

    @Test
    void registerLoginRefreshGetMeUpdateProfileLogoutAndDeleteAccount_happyPath() {
        String email = "alice-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        RegisterResponse reg = registerCandidate(email, "Alice Nguyen");

        assertThat(reg.getUser().getEmail()).isEqualTo(email);
        assertThat(reg.getUser().getDisplayName()).isEqualTo("Alice Nguyen");
        assertThat(reg.getUser().getRole()).isEqualTo(Role.ROLE_CANDIDATE);
        assertThat(reg.getUser().getStatus()).isEqualTo(UserStatus.USER_STATUS_ACTIVE);
        assertThat(reg.getTokens().getAccessToken()).isNotBlank();
        assertThat(reg.getTokens().getRefreshToken()).isNotBlank();
        assertThat(reg.getTokens().getTokenType()).isEqualTo("Bearer");

        // Duplicate local part on different domain still succeeds via auto-generated unique username
        String email2 = email.replace("@example.com", "@other.com");
        RegisterResponse reg2 = registerCandidate(email2, "Alice Two");
        assertThat(reg2.getUser().getEmail()).isEqualTo(email2);

        // Login
        LoginResponse login = publicStub.login(LoginRequest.newBuilder()
                .setEmail(email)
                .setPassword("SecurePass1!")
                .build());
        assertThat(login.getUser().getUserId()).isEqualTo(reg.getUser().getUserId());

        // GetMe
        var authedStub = stubWithToken(login.getTokens().getAccessToken());
        assertThat(authedStub.getMe(GetMeRequest.getDefaultInstance()).getUser().getDisplayName())
                .isEqualTo("Alice Nguyen");

        // UpdateProfile
        var updated = authedStub.updateProfile(UpdateProfileRequest.newBuilder()
                .setDisplayName("Alice Updated")
                .build());
        assertThat(updated.getUser().getDisplayName()).isEqualTo("Alice Updated");

        // Refresh
        RefreshResponse refreshed = publicStub.refresh(RefreshRequest.newBuilder()
                .setRefreshToken(login.getTokens().getRefreshToken())
                .build());
        assertThat(refreshed.getTokens().getAccessToken()).isNotBlank();
        assertThat(refreshed.getTokens().getRefreshToken()).isNotEqualTo(login.getTokens().getRefreshToken());

        // Logout revokes the new refresh token
        var refreshedStub = stubWithToken(refreshed.getTokens().getAccessToken());
        refreshedStub.logout(LogoutRequest.newBuilder()
                .setRefreshToken(refreshed.getTokens().getRefreshToken())
                .build());
        assertThatThrownBy(() -> publicStub.refresh(RefreshRequest.newBuilder()
                .setRefreshToken(refreshed.getTokens().getRefreshToken())
                .build()))
                .isInstanceOf(StatusRuntimeException.class)
                .extracting(e -> ((StatusRuntimeException) e).getStatus().getCode())
                .isEqualTo(Status.Code.UNAUTHENTICATED);

        // DeleteAccount
        UUID userId = UUID.fromString(reg.getUser().getUserId());
        doNothing().when(userPurgeGateway).purgeInterviewAndCv(userId);
        DeleteAccountResponse deleted = refreshedStub.deleteAccount(DeleteAccountRequest.newBuilder()
                .setPassword("SecurePass1!")
                .build());
        assertThat(deleted.getDeletedAt().getSeconds()).isPositive();
        verify(userPurgeGateway).purgeInterviewAndCv(userId);
    }

    @Test
    void adminOperations_listUsersSetRoleDisableEnable_enforceRbacAndWorkEndToEnd() {
        String adminEmail = "admin-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        LoginResponse adminLogin = registerAdmin(adminEmail);
        var adminStub = stubWithToken(adminLogin.getTokens().getAccessToken());

        String targetEmail = "target-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        RegisterResponse targetReg = registerCandidate(targetEmail, "Target User");
        var candidateStub = stubWithToken(targetReg.getTokens().getAccessToken());

        // Candidate cannot call admin RPCs
        assertThatThrownBy(() -> candidateStub.listUsers(ListUsersRequest.getDefaultInstance()))
                .isInstanceOf(StatusRuntimeException.class)
                .extracting(e -> ((StatusRuntimeException) e).getStatus().getCode())
                .isEqualTo(Status.Code.PERMISSION_DENIED);

        assertThatThrownBy(() -> candidateStub.setRole(SetRoleRequest.newBuilder()
                .setUserId(targetReg.getUser().getUserId())
                .setRole(Role.ROLE_ADMIN)
                .build()))
                .isInstanceOf(StatusRuntimeException.class)
                .extracting(e -> ((StatusRuntimeException) e).getStatus().getCode())
                .isEqualTo(Status.Code.PERMISSION_DENIED);

        // ListUsers with query + pagination
        ListUsersResponse listed = adminStub.listUsers(ListUsersRequest.newBuilder()
                .setPage(PageRequest.newBuilder().setPageSize(10).build())
                .setQuery(targetEmail)
                .build());
        assertThat(listed.getUsersList()).extracting(u -> u.getEmail()).containsExactly(targetEmail);

        // SetRole -> ROLE_SERVICE
        var roleUpdated = adminStub.setRole(SetRoleRequest.newBuilder()
                .setUserId(targetReg.getUser().getUserId())
                .setRole(Role.ROLE_SERVICE)
                .build());
        assertThat(roleUpdated.getUser().getRole()).isEqualTo(Role.ROLE_SERVICE);

        // DisableUser -> status DISABLED & login blocked
        var disabled = adminStub.disableUser(DisableUserRequest.newBuilder()
                .setUserId(targetReg.getUser().getUserId())
                .setReason("policy")
                .build());
        assertThat(disabled.getUser().getStatus()).isEqualTo(UserStatus.USER_STATUS_DISABLED);

        assertThatThrownBy(() -> publicStub.login(LoginRequest.newBuilder()
                .setEmail(targetEmail)
                .setPassword("SecurePass1!")
                .build()))
                .isInstanceOf(StatusRuntimeException.class)
                .extracting(e -> ((StatusRuntimeException) e).getStatus().getCode())
                .isEqualTo(Status.Code.PERMISSION_DENIED);

        // EnableUser -> status ACTIVE & login works again
        var enabled = adminStub.enableUser(EnableUserRequest.newBuilder()
                .setUserId(targetReg.getUser().getUserId())
                .build());
        assertThat(enabled.getUser().getStatus()).isEqualTo(UserStatus.USER_STATUS_ACTIVE);

        LoginResponse afterEnable = publicStub.login(LoginRequest.newBuilder()
                .setEmail(targetEmail)
                .setPassword("SecurePass1!")
                .build());
        assertThat(afterEnable.getTokens().getAccessToken()).isNotBlank();
    }

    @Test
    void getJwksAndIssueServiceToken_arePublicAndReturnExpectedContracts() {
        serviceClientProperties.getClients().put("interview-service", passwordEncoder.encode("shared-secret"));

        GetJwksResponse jwks = publicStub.getJwks(GetJwksRequest.getDefaultInstance());
        assertThat(jwks.getKeysCount()).isGreaterThanOrEqualTo(1);
        assertThat(jwks.getKeys(0).getKty()).isEqualTo("RSA");
        assertThat(jwks.getKeys(0).getAlg()).isEqualTo("RS256");

        IssueServiceTokenResponse tokenResp = publicStub.issueServiceToken(IssueServiceTokenRequest.newBuilder()
                .setClientId("interview-service")
                .setClientSecret("shared-secret")
                .addScopes("purge:user")
                .build());
        assertThat(tokenResp.getAccessToken()).isNotBlank();
        assertThat(tokenResp.getTokenType()).isEqualTo("Bearer");
        assertThat(tokenResp.getExpiresAt().getSeconds()).isPositive();

        assertThatThrownBy(() -> publicStub.issueServiceToken(IssueServiceTokenRequest.newBuilder()
                .setClientId("interview-service")
                .setClientSecret("bad-secret")
                .build()))
                .isInstanceOf(StatusRuntimeException.class)
                .extracting(e -> ((StatusRuntimeException) e).getStatus().getCode())
                .isEqualTo(Status.Code.UNAUTHENTICATED);
    }

    @Test
    void unauthenticatedCalls_toProtectedRpcs_returnUnauthenticated() {
        assertThatThrownBy(() -> publicStub.getMe(GetMeRequest.getDefaultInstance()))
                .isInstanceOf(StatusRuntimeException.class)
                .extracting(e -> ((StatusRuntimeException) e).getStatus().getCode())
                .isEqualTo(Status.Code.UNAUTHENTICATED);
    }
}
