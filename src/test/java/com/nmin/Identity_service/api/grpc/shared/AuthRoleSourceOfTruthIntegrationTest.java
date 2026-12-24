package com.nmin.Identity_service.api.grpc.shared;

import com.ngminphuc.interview.proto.common.Role;
import com.ngminphuc.interview.proto.identity.DeleteAccountRequest;
import com.ngminphuc.interview.proto.identity.DisableUserRequest;
import com.ngminphuc.interview.proto.identity.EnableUserRequest;
import com.ngminphuc.interview.proto.identity.IdentityServiceGrpc;
import com.ngminphuc.interview.proto.identity.ListUsersRequest;
import com.ngminphuc.interview.proto.identity.ListUsersResponse;
import com.ngminphuc.interview.proto.identity.LoginRequest;
import com.ngminphuc.interview.proto.identity.LoginResponse;
import com.ngminphuc.interview.proto.identity.RegisterRequest;
import com.ngminphuc.interview.proto.identity.RegisterResponse;
import com.ngminphuc.interview.proto.identity.SetRoleRequest;
import com.ngminphuc.interview.proto.identity.User;
import com.ngminphuc.interview.proto.identity.UserStatus;
import com.nmin.Identity_service.api.grpc.RbacFixture;
import com.nmin.Identity_service.api.grpc.TestClientIp;
import com.nmin.Identity_service.application.user.command.Caller;
import com.nmin.Identity_service.application.user.command.UpdateUserRoleCommand;
import com.nmin.Identity_service.application.user.command.UpdateUserStatusCommand;
import com.nmin.Identity_service.application.user.gateway.UserPurgeGateway;
import com.nmin.Identity_service.application.user.usecase.UpdateUserRoleUseCase;
import com.nmin.Identity_service.application.user.usecase.UpdateUserStatusUseCase;
import com.nmin.Identity_service.domain.user.exception.UserDomainException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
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

/**
 * B8 & B17 integration tests:
 * - B8: auth_role is the single source of truth for user roles (list, filter, count, last-admin checks).
 * - B17: RFC 5322 unquoted local-part characters (e.g. apostrophe) work end-to-end.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:authroledb;DB_CLOSE_DELAY=-1;MODE=PostgreSQL")
@AutoConfigureTestGrpcTransport
@ActiveProfiles("test")
class AuthRoleSourceOfTruthIntegrationTest {

    private static final String PASSWORD = "StrongPassword1!";

    @Autowired
    GrpcChannelFactory channelFactory;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    UserRepository userRepository;
    @Autowired
    UpdateUserStatusUseCase updateUserStatusUseCase;
    @Autowired
    UpdateUserRoleUseCase updateUserRoleUseCase;

    @MockitoBean
    UserPurgeGateway userPurgeGateway;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM refresh_tokens");
        jdbc.update("DELETE FROM auth_role");
        jdbc.update("DELETE FROM users");
        jdbc.update("DELETE FROM auth");
        RbacFixture.seed(jdbc);
    }

    @Test
    void authRoleOnlyAdmin_isListedFilteredAndProtected_andStaleUsersRoleIsIgnored() {
        // 1. Create an admin whose role exists ONLY in auth_role (users.role is NULL).
        RegisterResponse admin1Reg = register("admin1@example.com", "Admin One");
        UUID admin1Id = UUID.fromString(admin1Reg.getUser().getUserId());
        RbacFixture.makeAdmin(jdbc, "admin1@example.com");
        jdbc.update("UPDATE users SET role = NULL WHERE email = ?", "admin1@example.com");

        // 2. Create a regular user whose stale users.role says ADMIN, while auth_role says USER.
        register("fakeadmin@example.com", "Fake Admin");
        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE email = ?", "fakeadmin@example.com");

        // Only the real auth_role admin is counted.
        assertThat(userRepository.countActiveAdmins()).isEqualTo(1L);

        LoginResponse admin1Login = login("admin1@example.com");
        var admin1Stub = bearerStub(admin1Login.getTokens().getAccessToken());

        // Listed as ADMIN (fake admin is listed as CANDIDATE).
        ListUsersResponse allUsers = admin1Stub.listUsers(ListUsersRequest.newBuilder().build());
        assertThat(allUsers.getUsersList())
                .filteredOn(u -> u.getEmail().equals("admin1@example.com"))
                .extracting(User::getRole)
                .containsExactly(Role.ROLE_ADMIN);
        assertThat(allUsers.getUsersList())
                .filteredOn(u -> u.getEmail().equals("fakeadmin@example.com"))
                .extracting(User::getRole)
                .containsExactly(Role.ROLE_CANDIDATE);

        // Matched by ADMIN filter (fake admin is NOT matched).
        ListUsersResponse adminsOnly = admin1Stub.listUsers(
                ListUsersRequest.newBuilder().setRoleFilter(Role.ROLE_ADMIN).build());
        assertThat(adminsOnly.getUsersList())
                .extracting(User::getEmail)
                .containsExactly("admin1@example.com");

        // Last active admin cannot be demoted, disabled, or deleted.
        Caller otherCaller = Caller.admin(UUID.randomUUID());
        assertThatThrownBy(() -> updateUserRoleUseCase.execute(
                new UpdateUserRoleCommand(otherCaller, admin1Id, RbacFixture.USER_ROLE_ID)))
                .isInstanceOfSatisfying(UserDomainException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.LAST_ACTIVE_ADMIN));

        assertThatThrownBy(() -> updateUserStatusUseCase.execute(
                new UpdateUserStatusCommand(otherCaller, admin1Id, "INACTIVE")))
                .isInstanceOfSatisfying(UserDomainException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.LAST_ACTIVE_ADMIN));

        assertThatThrownBy(() -> admin1Stub.deleteAccount(
                DeleteAccountRequest.newBuilder().setPassword(PASSWORD).build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class,
                        e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.FAILED_PRECONDITION));

        // 3. Add a second auth_role-only admin (users.role is NULL for both).
        RegisterResponse admin2Reg = register("admin2@example.com", "Admin Two");
        String admin2Id = admin2Reg.getUser().getUserId();
        RbacFixture.makeAdmin(jdbc, "admin2@example.com");
        jdbc.update("UPDATE users SET role = NULL WHERE email = ?", "admin2@example.com");

        assertThat(userRepository.countActiveAdmins()).isEqualTo(2L);

        // With two active admins, disabling the second admin succeeds (then re-enable it).
        User disabled = admin1Stub.disableUser(DisableUserRequest.newBuilder()
                .setUserId(admin2Id)
                .build()).getUser();
        assertThat(disabled.getStatus()).isEqualTo(UserStatus.USER_STATUS_DISABLED);
        assertThat(userRepository.countActiveAdmins()).isEqualTo(1L);

        admin1Stub.enableUser(EnableUserRequest.newBuilder()
                .setUserId(admin2Id)
                .build());
        assertThat(userRepository.countActiveAdmins()).isEqualTo(2L);

        // With two active admins, demoting the second admin succeeds and takes effect on next token.
        User demoted = admin1Stub.setRole(SetRoleRequest.newBuilder()
                .setUserId(admin2Id)
                .setRole(Role.ROLE_CANDIDATE)
                .build()).getUser();
        assertThat(demoted.getRole()).isEqualTo(Role.ROLE_CANDIDATE);
        assertThat(userRepository.countActiveAdmins()).isEqualTo(1L);

        LoginResponse demotedLogin = login("admin2@example.com");
        assertThat(demotedLogin.getUser().getRole()).isEqualTo(Role.ROLE_CANDIDATE);

        // Re-promote admin2, then admin2 can delete its own account because admin1 is still active.
        admin1Stub.setRole(SetRoleRequest.newBuilder()
                .setUserId(admin2Id)
                .setRole(Role.ROLE_ADMIN)
                .build());
        assertThat(userRepository.countActiveAdmins()).isEqualTo(2L);

        LoginResponse admin2Login = login("admin2@example.com");
        bearerStub(admin2Login.getTokens().getAccessToken())
                .deleteAccount(DeleteAccountRequest.newBuilder().setPassword(PASSWORD).build());
        assertThat(userRepository.countActiveAdmins()).isEqualTo(1L);
    }

    @Test
    void apostropheEmail_registerLoginAdminSearchAndDeleteAccountAllWork() {
        String email = "o'brien@example.com";

        // Admin to search users
        register("search.admin@example.com", "Search Admin");
        RbacFixture.makeAdmin(jdbc, "search.admin@example.com");
        var adminStub = bearerStub(login("search.admin@example.com").getTokens().getAccessToken());

        // Register & login with apostrophe email
        RegisterResponse reg = register(email, "Conan O'Brien");
        assertThat(reg.getUser().getEmail()).isEqualTo(email);
        String username = jdbc.queryForObject("SELECT username FROM users WHERE email = ?", String.class, email);
        assertThat(username).matches("^[A-Za-z0-9_]{3,50}$");

        LoginResponse loggedIn = login(email);
        assertThat(loggedIn.getUser().getEmail()).isEqualTo(email);

        // Admin search finds the user
        ListUsersResponse found = adminStub.listUsers(
                ListUsersRequest.newBuilder().setQuery("o'brien").build());
        assertThat(found.getUsersList())
                .extracting(User::getEmail)
                .containsExactly(email);

        // Account deletion succeeds
        bearerStub(loggedIn.getTokens().getAccessToken())
                .deleteAccount(DeleteAccountRequest.newBuilder().setPassword(PASSWORD).build());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE email = ? AND deleted_at IS NULL",
                Integer.class, email)).isZero();
    }

    private RegisterResponse register(String email, String displayName) {
        return publicStub().register(RegisterRequest.newBuilder()
                .setEmail(email)
                .setPassword(PASSWORD)
                .setDisplayName(displayName)
                .build());
    }

    private LoginResponse login(String email) {
        return publicStub().login(LoginRequest.newBuilder()
                .setEmail(email)
                .setPassword(PASSWORD)
                .build());
    }

    private IdentityServiceGrpc.IdentityServiceBlockingStub publicStub() {
        return IdentityServiceGrpc.newBlockingStub(channelFactory.createChannel("test"))
                .withInterceptors(TestClientIp.unique());
    }

    private IdentityServiceGrpc.IdentityServiceBlockingStub bearerStub(String accessToken) {
        return IdentityServiceGrpc.newBlockingStub(channelFactory.createChannel("test"))
                .withInterceptors(TestClientIp.bearer(accessToken));
    }
}
