package com.nmin.Identity_service.api.grpc.shared;

import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.util.Base64URL;
import com.nimbusds.jwt.SignedJWT;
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
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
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

    private static Status.Code codeOf(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        Throwable thrown = org.assertj.core.api.Assertions.catchThrowable(call);
        assertThat(thrown).isInstanceOf(StatusRuntimeException.class);
        return ((StatusRuntimeException) thrown).getStatus().getCode();
    }

    private static String uniqueEmail() {
        return "u-" + UUID.randomUUID() + "@example.com";
    }

    private LoginResponse registerAndLogin(String email) {
        registerCandidate(email, "Test User");
        return publicStub.login(LoginRequest.newBuilder().setEmail(email).setPassword("SecurePass1!").build());
    }

    private static RSAKey toRsaKey(com.ngminphuc.interview.proto.identity.Jwk jwk) {
        return new RSAKey.Builder(new Base64URL(jwk.getN()), new Base64URL(jwk.getE())).keyID(jwk.getKid()).build();
    }

    @Test
    void register_withInvalidInput_orDuplicateEmail_returnsInvalidArgumentOrAlreadyExists() {
        assertThat(codeOf(() -> publicStub.register(RegisterRequest.newBuilder()
                .setEmail("not-an-email").setPassword("SecurePass1!").setDisplayName("X").build())))
                .isEqualTo(Status.Code.INVALID_ARGUMENT);
        assertThat(codeOf(() -> publicStub.register(RegisterRequest.newBuilder()
                .setEmail(uniqueEmail()).setPassword("short").setDisplayName("X").build())))
                .isEqualTo(Status.Code.INVALID_ARGUMENT);

        String email = uniqueEmail();
        registerCandidate(email, "First");
        assertThat(codeOf(() -> registerCandidate(email, "Second"))).isEqualTo(Status.Code.ALREADY_EXISTS);
    }

    @Test
    void login_withWrongPasswordOrUnknownEmail_returnsUnauthenticated() {
        String email = uniqueEmail();
        registerCandidate(email, "Login User");

        assertThat(codeOf(() -> publicStub.login(LoginRequest.newBuilder()
                .setEmail(email).setPassword("WrongPassword99!").build())))
                .isEqualTo(Status.Code.UNAUTHENTICATED);
        assertThat(codeOf(() -> publicStub.login(LoginRequest.newBuilder()
                .setEmail(uniqueEmail()).setPassword("AnyPassword1!").build())))
                .isEqualTo(Status.Code.UNAUTHENTICATED);
    }

    @Test
    void refresh_withInvalidAccessOrReusedToken_returnsUnauthenticated() {
        LoginResponse login = registerAndLogin(uniqueEmail());
        String refreshToken = login.getTokens().getRefreshToken();

        assertThat(codeOf(() -> publicStub.refresh(RefreshRequest.newBuilder()
                .setRefreshToken("not-a-real-token").build()))).isEqualTo(Status.Code.UNAUTHENTICATED);
        assertThat(codeOf(() -> publicStub.refresh(RefreshRequest.newBuilder()
                .setRefreshToken(login.getTokens().getAccessToken()).build())))
                .as("an access token is not a refresh token").isEqualTo(Status.Code.UNAUTHENTICATED);

        String rotated = publicStub.refresh(RefreshRequest.newBuilder().setRefreshToken(refreshToken).build())
                .getTokens().getRefreshToken();
        publicStub.refresh(RefreshRequest.newBuilder().setRefreshToken(rotated).build());
        assertThat(codeOf(() -> publicStub.refresh(RefreshRequest.newBuilder().setRefreshToken(refreshToken).build())))
                .as("a rotated refresh token cannot be reused").isEqualTo(Status.Code.UNAUTHENTICATED);
    }

    @Test
    void logout_requiresAuthentication_andRejectsBlankRefreshToken() {
        LoginResponse login = registerAndLogin(uniqueEmail());

        assertThat(codeOf(() -> publicStub.logout(LogoutRequest.newBuilder().setRefreshToken("x").build())))
                .isEqualTo(Status.Code.UNAUTHENTICATED);
        assertThat(codeOf(() -> stubWithToken("fake-access-token")
                .logout(LogoutRequest.newBuilder().setRefreshToken("x").build())))
                .isEqualTo(Status.Code.UNAUTHENTICATED);
        assertThat(codeOf(() -> stubWithToken(login.getTokens().getAccessToken())
                .logout(LogoutRequest.newBuilder().setRefreshToken(" ").build())))
                .isEqualTo(Status.Code.INVALID_ARGUMENT);
    }

    @Test
    void everyProtectedRpc_withoutToken_returnsUnauthenticated() {
        String id = UUID.randomUUID().toString();
        java.util.List<org.assertj.core.api.ThrowableAssert.ThrowingCallable> calls = java.util.List.of(
                () -> publicStub.getMe(GetMeRequest.getDefaultInstance()),
                () -> publicStub.updateProfile(UpdateProfileRequest.newBuilder().setDisplayName("A").build()),
                () -> publicStub.listUsers(ListUsersRequest.getDefaultInstance()),
                () -> publicStub.setRole(SetRoleRequest.newBuilder().setUserId(id).setRole(Role.ROLE_ADMIN).build()),
                () -> publicStub.disableUser(DisableUserRequest.newBuilder().setUserId(id).build()),
                () -> publicStub.enableUser(EnableUserRequest.newBuilder().setUserId(id).build()),
                () -> publicStub.deleteAccount(DeleteAccountRequest.newBuilder().setPassword("SecurePass1!").build()),
                () -> publicStub.logout(LogoutRequest.newBuilder().setRefreshToken("x").build()));
        for (var call : calls) {
            assertThat(codeOf(call)).isEqualTo(Status.Code.UNAUTHENTICATED);
        }
    }

    @Test
    void invalidAccessToken_isRejectedOnProtectedRpc() {
        assertThat(codeOf(() -> stubWithToken("garbage.token.value").getMe(GetMeRequest.getDefaultInstance())))
                .isEqualTo(Status.Code.UNAUTHENTICATED);
    }

    @Test
    void candidate_cannotDisableOrEnableUsers() {
        RegisterResponse candidate = registerCandidate(uniqueEmail(), "Candidate");
        var candidateStub = stubWithToken(candidate.getTokens().getAccessToken());
        String id = candidate.getUser().getUserId();

        assertThat(codeOf(() -> candidateStub.disableUser(DisableUserRequest.newBuilder().setUserId(id).build())))
                .isEqualTo(Status.Code.PERMISSION_DENIED);
        assertThat(codeOf(() -> candidateStub.enableUser(EnableUserRequest.newBuilder().setUserId(id).build())))
                .isEqualTo(Status.Code.PERMISSION_DENIED);
    }

    @Test
    void listUsers_clampsOversizedPage_rejectsBadToken_andFiltersByStatus() {
        var adminStub = stubWithToken(registerAdmin(uniqueEmail()).getTokens().getAccessToken());
        String targetEmail = uniqueEmail();
        registerCandidate(targetEmail, "Filter Target");

        ListUsersResponse big = adminStub.listUsers(ListUsersRequest.newBuilder()
                .setPage(PageRequest.newBuilder().setPageSize(10_000).build()).build());
        assertThat(big.getUsersCount()).isBetween(1, 100);

        assertThat(codeOf(() -> adminStub.listUsers(ListUsersRequest.newBuilder()
                .setPage(PageRequest.newBuilder().setPageToken("%%%not-base64%%%").build()).build())))
                .isEqualTo(Status.Code.INVALID_ARGUMENT);

        ListUsersResponse active = adminStub.listUsers(ListUsersRequest.newBuilder()
                .setStatusFilter(UserStatus.USER_STATUS_ACTIVE).setQuery(targetEmail).build());
        assertThat(active.getUsersList()).extracting(u -> u.getEmail()).containsExactly(targetEmail);
        ListUsersResponse disabled = adminStub.listUsers(ListUsersRequest.newBuilder()
                .setStatusFilter(UserStatus.USER_STATUS_DISABLED).setQuery(targetEmail).build());
        assertThat(disabled.getUsersList()).isEmpty();
    }

    @Test
    void adminUserRpcs_rejectBadInput_andUnknownUsers() {
        var adminStub = stubWithToken(registerAdmin(uniqueEmail()).getTokens().getAccessToken());
        String known = registerCandidate(uniqueEmail(), "Known").getUser().getUserId();
        String unknown = UUID.randomUUID().toString();

        assertThat(codeOf(() -> adminStub.setRole(SetRoleRequest.newBuilder()
                .setUserId("not-a-uuid").setRole(Role.ROLE_ADMIN).build()))).isEqualTo(Status.Code.INVALID_ARGUMENT);
        assertThat(codeOf(() -> adminStub.setRole(SetRoleRequest.newBuilder()
                .setUserId("").setRole(Role.ROLE_ADMIN).build()))).isEqualTo(Status.Code.INVALID_ARGUMENT);
        assertThat(codeOf(() -> adminStub.setRole(SetRoleRequest.newBuilder()
                .setUserId(known).setRole(Role.ROLE_UNSPECIFIED).build()))).isEqualTo(Status.Code.INVALID_ARGUMENT);
        assertThat(codeOf(() -> adminStub.setRole(SetRoleRequest.newBuilder()
                .setUserId(unknown).setRole(Role.ROLE_ADMIN).build()))).isEqualTo(Status.Code.NOT_FOUND);
        assertThat(codeOf(() -> adminStub.disableUser(DisableUserRequest.newBuilder().setUserId("bad").build())))
                .isEqualTo(Status.Code.INVALID_ARGUMENT);
        assertThat(codeOf(() -> adminStub.disableUser(DisableUserRequest.newBuilder().setUserId(unknown).build())))
                .isEqualTo(Status.Code.NOT_FOUND);
        assertThat(codeOf(() -> adminStub.enableUser(EnableUserRequest.newBuilder().setUserId(unknown).build())))
                .isEqualTo(Status.Code.NOT_FOUND);
    }

    @Test
    void updateProfile_rejectsBlankOrTooLongDisplayName_andNoFieldKeepsProfile() {
        RegisterResponse reg = registerCandidate(uniqueEmail(), "Keep Me");
        var stub = stubWithToken(reg.getTokens().getAccessToken());

        assertThat(codeOf(() -> stub.updateProfile(UpdateProfileRequest.newBuilder().setDisplayName(" ").build())))
                .isEqualTo(Status.Code.INVALID_ARGUMENT);
        assertThat(codeOf(() -> stub.updateProfile(
                UpdateProfileRequest.newBuilder().setDisplayName("x".repeat(256)).build())))
                .isEqualTo(Status.Code.INVALID_ARGUMENT);
        assertThat(stub.updateProfile(UpdateProfileRequest.getDefaultInstance()).getUser().getDisplayName())
                .isEqualTo("Keep Me");
    }

    @Test
    void deleteAccount_wrongPasswordIsRejected_downstreamFailureIsRetryable_andSessionDiesAfterwards() {
        String email = uniqueEmail();
        LoginResponse login = registerAndLogin(email);
        UUID userId = UUID.fromString(login.getUser().getUserId());
        var stub = stubWithToken(login.getTokens().getAccessToken());
        DeleteAccountRequest request = DeleteAccountRequest.newBuilder().setPassword("SecurePass1!").build();

        assertThat(codeOf(() -> stub.deleteAccount(DeleteAccountRequest.newBuilder().setPassword("Wrong-pass9!").build())))
                .isEqualTo(Status.Code.UNAUTHENTICATED);

        doThrow(new IdentityException(UserErrorCode.DOWNSTREAM_UNAVAILABLE, "Interview down"))
                .doNothing()
                .when(userPurgeGateway).purgeInterviewAndCv(any());
        assertThat(codeOf(() -> stub.deleteAccount(request))).isEqualTo(Status.Code.UNAVAILABLE);

        assertThat(stub.deleteAccount(request).getDeletedAt().getSeconds()).isPositive();
        verify(userPurgeGateway, org.mockito.Mockito.times(2)).purgeInterviewAndCv(userId);

        assertThat(codeOf(() -> stub.getMe(GetMeRequest.getDefaultInstance())))
                .as("token is invalid right after deletion").isEqualTo(Status.Code.UNAUTHENTICATED);
        assertThat(codeOf(() -> publicStub.login(LoginRequest.newBuilder()
                .setEmail(email).setPassword("SecurePass1!").build())))
                .as("login is impossible after deletion").isEqualTo(Status.Code.UNAUTHENTICATED);
    }

    @Test
    void getJwks_keyVerifiesLoginAccessToken_withoutAnyAuthorizationHeader() throws Exception {
        String accessToken = registerAndLogin(uniqueEmail()).getTokens().getAccessToken();

        GetJwksResponse jwks = publicStub.getJwks(GetJwksRequest.getDefaultInstance());
        SignedJWT jwt = SignedJWT.parse(accessToken);
        var jwk = jwks.getKeysList().stream()
                .filter(k -> k.getKid().equals(jwt.getHeader().getKeyID())).findFirst();
        assertThat(jwk).as("JWKS contains the kid of the signing key").isPresent();
        assertThat(jwt.verify(new RSASSAVerifier(toRsaKey(jwk.get())))).isTrue();
    }

    @Test
    void issueServiceToken_returnsFiveMinuteServiceJwt_verifiedByJwks_andRejectsUnknownClient() throws Exception {
        serviceClientProperties.getClients().put("interview-service", passwordEncoder.encode("shared-secret"));

        IssueServiceTokenResponse resp = publicStub.issueServiceToken(IssueServiceTokenRequest.newBuilder()
                .setClientId("interview-service").setClientSecret("shared-secret").build());
        SignedJWT jwt = SignedJWT.parse(resp.getAccessToken());
        var jwk = publicStub.getJwks(GetJwksRequest.getDefaultInstance()).getKeysList().stream()
                .filter(k -> k.getKid().equals(jwt.getHeader().getKeyID())).findFirst();
        assertThat(jwk).isPresent();
        assertThat(jwt.verify(new RSASSAVerifier(toRsaKey(jwk.get())))).isTrue();
        assertThat(jwt.getJWTClaimsSet().getStringListClaim("roles")).containsExactly("SERVICE");
        long ttl = jwt.getJWTClaimsSet().getExpirationTime().toInstant().getEpochSecond()
                - jwt.getJWTClaimsSet().getIssueTime().toInstant().getEpochSecond();
        assertThat(ttl).isEqualTo(300L);

        assertThat(codeOf(() -> publicStub.issueServiceToken(IssueServiceTokenRequest.newBuilder()
                .setClientId("no-such-client").setClientSecret("shared-secret").build())))
                .isEqualTo(Status.Code.UNAUTHENTICATED);
    }

    @Test
    void credentialRpcs_areRateLimitedPerIp_afterTenCalls() {
        var limited = stubWithIp();
        LoginRequest request = LoginRequest.newBuilder().setEmail(uniqueEmail()).setPassword("AnyPassword1!").build();
        for (int i = 0; i < 10; i++) {
            assertThat(codeOf(() -> limited.login(request))).as("call %d", i + 1).isEqualTo(Status.Code.UNAUTHENTICATED);
        }
        assertThat(codeOf(() -> limited.login(request))).isEqualTo(Status.Code.RESOURCE_EXHAUSTED);
        assertThat(codeOf(() -> limited.register(RegisterRequest.newBuilder()
                .setEmail(uniqueEmail()).setPassword("AnyPassword1!").setDisplayName("Test").build())))
                .as("Register and Login share one bucket per IP").isEqualTo(Status.Code.RESOURCE_EXHAUSTED);
        assertThat(codeOf(() -> limited.refresh(RefreshRequest.newBuilder().setRefreshToken("x").build())))
                .as("Refresh uses its own 60/min bucket per IP").isEqualTo(Status.Code.UNAUTHENTICATED);

        // another IP is unaffected
        LoginRequest otherRequest = LoginRequest.newBuilder().setEmail(uniqueEmail()).setPassword("AnyPassword1!").build();
        assertThat(codeOf(() -> stubWithIp().login(otherRequest))).as("other IP").isEqualTo(Status.Code.UNAUTHENTICATED);
    }

    @Test
    void email_isCaseInsensitive_acrossRegisterAndLogin() {
        String lowerEmail = uniqueEmail().toLowerCase(java.util.Locale.ROOT);
        String upperEmail = lowerEmail.toUpperCase(java.util.Locale.ROOT);

        var stub = stubWithIp();
        RegisterResponse reg = stub.register(RegisterRequest.newBuilder()
                .setEmail(lowerEmail)
                .setPassword("StrongPass1!")
                .setDisplayName("Case User")
                .build());
        assertThat(reg.getUser().getEmail()).isEqualTo(lowerEmail);

        // Logging in with uppercase email succeeds
        LoginResponse login = stub.login(LoginRequest.newBuilder()
                .setEmail(upperEmail)
                .setPassword("StrongPass1!")
                .build());
        assertThat(login.getUser().getEmail()).isEqualTo(lowerEmail);

        // Registering again with uppercase email is rejected as duplicate
        assertThat(codeOf(() -> stub.register(RegisterRequest.newBuilder()
                .setEmail(upperEmail)
                .setPassword("StrongPass1!")
                .setDisplayName("Case User 2")
                .build())))
                .isEqualTo(Status.Code.ALREADY_EXISTS);
    }

    @Test
    void listUsers_escapesLikeWildcards_andPreservesOffsetWhenPageSizeChanges() {
        String tag = UUID.randomUUID().toString().substring(0, 6);
        LoginResponse admin = registerAdmin("admin-" + tag + "@example.com");
        var adminStub = stubWithToken(admin.getTokens().getAccessToken());

        registerCandidate("plain-" + tag + "@example.com", "Plain " + tag);
        registerCandidate("under_" + tag + "@example.com", "Under_" + tag);
        registerCandidate("pct-" + tag + "@example.com", "Pct%100 " + tag);

        // Searching for literal "%" only matches the user with "%" in full_name, not all users
        ListUsersResponse pctRes = adminStub.listUsers(ListUsersRequest.newBuilder()
                .setQuery("pct%100 " + tag)
                .build());
        assertThat(pctRes.getUsersList()).extracting(u -> u.getDisplayName())
                .containsExactly("Pct%100 " + tag);

        // Searching for literal "_" is case-insensitive and only matches the user with "_"
        ListUsersResponse underRes = adminStub.listUsers(ListUsersRequest.newBuilder()
                .setQuery("UNDER_" + tag)
                .build());
        assertThat(underRes.getUsersList()).extracting(u -> u.getDisplayName())
                .containsExactly("Under_" + tag);

        // Changing page_size mid-pagination (size 1 -> size 2) returns all 3 matching users without duplicates
        ListUsersResponse p1 = adminStub.listUsers(ListUsersRequest.newBuilder()
                .setQuery(tag)
                .setPage(PageRequest.newBuilder().setPageSize(1).build())
                .build());
        assertThat(p1.getUsersCount()).isEqualTo(1);
        assertThat(p1.getPage().getNextPageToken()).isNotBlank();

        ListUsersResponse p2 = adminStub.listUsers(ListUsersRequest.newBuilder()
                .setQuery(tag)
                .setPage(PageRequest.newBuilder()
                        .setPageSize(3)
                        .setPageToken(p1.getPage().getNextPageToken())
                        .build())
                .build());
        assertThat(p2.getUsersCount()).isEqualTo(3);
        assertThat(p2.getUsersList()).extracting(u -> u.getUserId())
                .doesNotContain(p1.getUsers(0).getUserId());

        // Admin cannot disable themselves
        assertThat(codeOf(() -> adminStub.disableUser(DisableUserRequest.newBuilder()
                .setUserId(admin.getUser().getUserId())
                .build())))
                .isEqualTo(Status.Code.PERMISSION_DENIED);
    }

    @Test
    void deleteAccount_scrubsPiiDeletesRefreshTokensAndAllowsReRegistration() {
        doNothing().when(userPurgeGateway).purgeInterviewAndCv(any());
        String email = uniqueEmail();
        RegisterResponse reg = registerCandidate(email, "Sensitive Name");
        String userId = reg.getUser().getUserId();

        var userStub = stubWithToken(reg.getTokens().getAccessToken());
        userStub.deleteAccount(DeleteAccountRequest.newBuilder().setPassword("SecurePass1!").build());

        var userRow = jdbc.queryForMap(
                "SELECT email, username, full_name, status, deleted_at FROM users WHERE user_id = ?",
                UUID.fromString(userId));
        assertThat(userRow.get("DELETED_AT")).isNotNull();
        assertThat(userRow.get("EMAIL")).isEqualTo("deleted-" + userId + "@deleted.invalid");
        assertThat(userRow.get("USERNAME")).isEqualTo("deleted_" + userId.replace("-", ""));
        assertThat(userRow.get("FULL_NAME")).isNull();
        assertThat(userRow.get("STATUS")).isEqualTo("INACTIVE");

        var authRow = jdbc.queryForMap(
                "SELECT a.email, a.password_hash, a.deleted_at FROM auth a JOIN users u ON u.auth_id = a.auth_id WHERE u.user_id = ?",
                UUID.fromString(userId));
        assertThat(authRow.get("DELETED_AT")).isNotNull();
        assertThat(authRow.get("EMAIL")).isNull();
        assertThat(authRow.get("PASSWORD_HASH")).isNull();

        Integer tokenCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ?",
                Integer.class,
                UUID.fromString(userId));
        assertThat(tokenCount).isZero();

        // Login with deleted email fails cleanly with UNAUTHENTICATED
        assertThat(codeOf(() -> stubWithIp().login(LoginRequest.newBuilder()
                .setEmail(email)
                .setPassword("SecurePass1!")
                .build())))
                .isEqualTo(Status.Code.UNAUTHENTICATED);

        // Same email can be registered again
        RegisterResponse reReg = registerCandidate(email, "New Name");
        assertThat(reReg.getUser().getEmail()).isEqualTo(email);
        assertThat(reReg.getUser().getUserId()).isNotEqualTo(userId);
    }
}
