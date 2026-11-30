package com.nmin.Identity_service.api.grpc.admin;

import com.nmin.Identity_service.api.grpc.RbacFixture;
import com.nmin.Identity_service.api.grpc.TestClientIp;
import com.nmin.identity.grpc.AdminServiceGrpc;
import com.nmin.identity.grpc.AuthServiceGrpc;
import com.nmin.identity.grpc.ListUsersRequest;
import com.nmin.identity.grpc.ListUsersResponse;
import com.nmin.identity.grpc.LoginRequest;
import com.nmin.identity.grpc.LoginResponse;
import com.nmin.identity.grpc.RegisterRequest;
import com.nmin.identity.grpc.RoleAction;
import com.nmin.identity.grpc.UpdateUserRoleRequest;
import com.nmin.identity.grpc.UpdateUserRoleResponse;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@AutoConfigureTestGrpcTransport
@ActiveProfiles("test")
class AdminGrpcServiceTest {

    // Seeded ADMIN role id (V20260703__init_schema.sql); proto role_id is a UUID, never a role name
    private static final String ADMIN_ROLE_ID = "00000000-0000-0000-0000-000000000001";

    @Autowired
    GrpcChannelFactory channelFactory;

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    AdminServiceGrpc.AdminServiceBlockingStub stub;
    AuthServiceGrpc.AuthServiceBlockingStub authStub;

    @BeforeEach
    void setUp() {
        RbacFixture.seed(jdbc);
        authStub = AuthServiceGrpc.newBlockingStub(channelFactory.createChannel("test"))
                .withInterceptors(TestClientIp.unique());
        // every Admin RPC needs a JWT carrying the admin:* permissions
        String adminEmail = uniqueEmail();
        registerUserAndGetId(adminEmail);
        RbacFixture.makeAdmin(jdbc, adminEmail);
        String adminToken = authStub.login(LoginRequest.newBuilder()
                .setEmail(adminEmail).setPassword("SecurePass1!").build()).getAccessToken();
        stub = AdminServiceGrpc.newBlockingStub(channelFactory.createChannel("test"))
                .withInterceptors(TestClientIp.bearer(adminToken));
    }

    // ----------------------------------------------------------------
    // helpers
    // ----------------------------------------------------------------

    private String uniqueEmail() {
        return "admin-test-" + UUID.randomUUID() + "@example.com";
    }

    private String registerUserAndGetId(String email) {
        String username = "u_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        authStub.register(RegisterRequest.newBuilder()
                .setEmail(email)
                .setPassword("SecurePass1!")
                .setUsername(username)
                .setFullName("Test User")
                .build());
        LoginResponse login = authStub.login(LoginRequest.newBuilder()
                .setEmail(email)
                .setPassword("SecurePass1!")
                .build());
        return login.getUser().getUserId();
    }

    @Nested
    class ListUsersTests {

        @Test
        void listUsers_whenValidRequest_returnsPagedResponse() {
            ListUsersRequest request = ListUsersRequest.newBuilder()
                    .setPage(0)
                    .setSize(10)
                    .build();

            ListUsersResponse response = stub.listUsers(request);

            assertThat(response.hasPageInfo()).isTrue();
            assertThat(response.getPageInfo().getPage()).isEqualTo(0);
            assertThat(response.getPageInfo().getSize()).isEqualTo(10);
            assertThat(response.getUsersList()).isNotNull();
        }

        @Test
        void listUsers_withStatusFilterAndSearch_returnsFilteredResults() {
            String email = uniqueEmail();
            registerUserAndGetId(email);

            ListUsersRequest request = ListUsersRequest.newBuilder()
                    .setPage(0)
                    .setSize(10)
                    .setStatusFilter(com.nmin.identity.grpc.UserStatus.USER_STATUS_ACTIVE)
                    .setSearch(email)
                    .build();

            ListUsersResponse response = stub.listUsers(request);

            assertThat(response.getUsersList()).hasSize(1);
            assertThat(response.getUsers(0).getEmail()).isEqualTo(email);
            assertThat(response.getUsers(0).getFullName()).isNotEmpty();
            assertThat(response.getUsers(0).getStatus()).isEqualTo(com.nmin.identity.grpc.UserStatus.USER_STATUS_ACTIVE);
        }

        @Test
        void listUsers_whenSizeAboveCap_throwsInvalidArgument() {
            ListUsersRequest request = ListUsersRequest.newBuilder().setPage(0).setSize(101).build();

            assertThatThrownBy(() -> stub.listUsers(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
        }

        @Test
        void listUsers_whenSizeIsZero_throwsInvalidArgument() {
            ListUsersRequest request = ListUsersRequest.newBuilder()
                    .setPage(0)
                    .setSize(0)
                    .build();

            assertThatThrownBy(() -> stub.listUsers(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
        }
    }

    @Nested
    class UpdateUserRoleTests {

        @Test
        void updateUserRole_whenUserExists_returnsUpdatedRoles() {
            String userId = registerUserAndGetId(uniqueEmail());

            UpdateUserRoleRequest request = UpdateUserRoleRequest.newBuilder()
                    .setUserId(userId)
                    .setRoleId(ADMIN_ROLE_ID)
                    .setAction(RoleAction.ROLE_ACTION_ADD)
                    .build();

            UpdateUserRoleResponse response = stub.updateUserRole(request);

            assertThat(response.getUserId()).isEqualTo(userId);
            // response lists role names; the request addressed the role by UUID
            assertThat(response.getRolesList()).contains("ADMIN");
        }

        @Test
        void updateUserRole_whenUserNotFound_throwsNotFound() {
            UpdateUserRoleRequest request = UpdateUserRoleRequest.newBuilder()
                    .setUserId(UUID.randomUUID().toString())
                    .setRoleId(ADMIN_ROLE_ID)
                    .setAction(RoleAction.ROLE_ACTION_ADD)
                    .build();

            assertThatThrownBy(() -> stub.updateUserRole(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.NOT_FOUND));
        }

        @Test
        void updateUserRole_whenUserIdIsInvalidUuid_throwsInvalidArgument() {
            UpdateUserRoleRequest request = UpdateUserRoleRequest.newBuilder()
                    .setUserId("not-a-uuid")
                    .setRoleId(ADMIN_ROLE_ID)
                    .setAction(RoleAction.ROLE_ACTION_ADD)
                    .build();

            assertThatThrownBy(() -> stub.updateUserRole(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
        }

        @Test
        void updateUserRole_whenRoleIdIsRoleNameInsteadOfUuid_throwsInvalidArgument() {
            String userId = registerUserAndGetId(uniqueEmail());

            UpdateUserRoleRequest request = UpdateUserRoleRequest.newBuilder()
                    .setUserId(userId)
                    .setRoleId("ADMIN")
                    .setAction(RoleAction.ROLE_ACTION_ADD)
                    .build();

            assertThatThrownBy(() -> stub.updateUserRole(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
        }

        @Test
        void updateUserRole_whenRoleIdIsBlank_throwsInvalidArgument() {
            String userId = registerUserAndGetId(uniqueEmail());

            UpdateUserRoleRequest request = UpdateUserRoleRequest.newBuilder()
                    .setUserId(userId)
                    .setRoleId("")
                    .setAction(RoleAction.ROLE_ACTION_ADD)
                    .build();

            assertThatThrownBy(() -> stub.updateUserRole(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
        }

        @Test
        void updateUserRole_whenActionIsRemove_throwsInvalidArgument() {
            String userId = registerUserAndGetId(uniqueEmail());

            UpdateUserRoleRequest request = UpdateUserRoleRequest.newBuilder()
                    .setUserId(userId)
                    .setRoleId(ADMIN_ROLE_ID)
                    .setAction(RoleAction.ROLE_ACTION_REMOVE)
                    .build();

            assertThatThrownBy(() -> stub.updateUserRole(request))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
        }
    }
}
