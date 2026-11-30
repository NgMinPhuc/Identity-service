package com.nmin.Identity_service.api.grpc.user;

import com.nmin.Identity_service.api.grpc.RbacFixture;
import com.nmin.Identity_service.api.grpc.TestClientIp;
import com.nmin.identity.grpc.AuthServiceGrpc;

import com.nmin.identity.grpc.GetProfileRequest;
import com.nmin.identity.grpc.GetProfileResponse;
import com.nmin.identity.grpc.LoginRequest;
import com.nmin.identity.grpc.LoginResponse;
import com.nmin.identity.grpc.RegisterRequest;
import com.nmin.identity.grpc.UpdateProfileRequest;
import com.nmin.identity.grpc.UpdateProfileResponse;
import com.nmin.identity.grpc.UserServiceGrpc;
import com.nmin.identity.grpc.UserStatus;
import org.junit.jupiter.api.Disabled;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@AutoConfigureTestGrpcTransport
@ActiveProfiles("test")
class UserGrpcServiceTest {

    @Autowired
    GrpcChannelFactory channelFactory;

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    AuthServiceGrpc.AuthServiceBlockingStub authStub;
    UserServiceGrpc.UserServiceBlockingStub userStub;
    String callerUserId;

    @BeforeEach
    void setUp() {
        authStub = AuthServiceGrpc.newBlockingStub(channelFactory.createChannel("test"))
                .withInterceptors(TestClientIp.unique());
        RbacFixture.seed(jdbc);
        // Profile RPCs need a JWT. The caller is an admin so the object-level policy lets the tests address any user id.
        String adminEmail = uniqueEmail();
        registerAndLogin(adminEmail);
        RbacFixture.makeAdmin(jdbc, adminEmail);
        LoginResponse adminLogin = authStub.login(LoginRequest.newBuilder()
                .setEmail(adminEmail).setPassword("SecurePass1!").build());
        callerUserId = adminLogin.getUser().getUserId();
        String adminToken = adminLogin.getAccessToken();
        userStub = UserServiceGrpc.newBlockingStub(channelFactory.createChannel("test"))
                .withInterceptors(TestClientIp.bearer(adminToken));
    }

    // ----------------------------------------------------------------
    // helpers
    // ----------------------------------------------------------------

    private String uniqueEmail() {
        return "test-" + UUID.randomUUID() + "@example.com";
    }

    private LoginResponse registerAndLogin(String email) {
        String username = "u_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        authStub.register(RegisterRequest.newBuilder()
                .setEmail(email)
                .setPassword("SecurePass1!")
                .setUsername(username)
                .setFullName("Test User")
                .build());
        return authStub.login(LoginRequest.newBuilder()
                .setEmail(email)
                .setPassword("SecurePass1!")
                .build());
    }

    // ================================================================
    // GetProfile
    // ================================================================

    @Nested
    class GetProfileTests {

        @Test
        void getProfile_withValidUserId_returnsUserProfile() {
            String email = uniqueEmail();
            LoginResponse login = registerAndLogin(email);
            String userId = login.getUser().getUserId();

            GetProfileRequest request = GetProfileRequest.newBuilder()
                    .setUserId(userId)
                    .build();

            GetProfileResponse response = userStub.getProfile(request);

            assertThat(response.getUserId()).isEqualTo(userId);
            assertThat(response.getStatus()).isEqualTo(UserStatus.USER_STATUS_ACTIVE);
        }

        @Test
        void getProfile_profileFieldsMatchRegistrationData() {
            String email = uniqueEmail();
            LoginResponse login = registerAndLogin(email);
            String userId = login.getUser().getUserId();

            GetProfileResponse response = userStub.getProfile(
                    GetProfileRequest.newBuilder().setUserId(userId).build());

            assertThat(response.getUserId()).isEqualTo(userId);
            assertThat(response.getEmail()).isEqualTo(email);
            assertThat(response.getUsername()).isNotEmpty();
        }

        @Test
        void getProfile_withNonExistentUserId_throwsStatusNotFound() {
            String randomId = UUID.randomUUID().toString();

            assertThatThrownBy(() -> userStub.getProfile(
                    GetProfileRequest.newBuilder().setUserId(randomId).build()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.NOT_FOUND));
        }

        @Test
        void getProfile_withMalformedUserId_throwsStatusInvalidArgument() {
            assertThatThrownBy(() -> userStub.getProfile(
                    GetProfileRequest.newBuilder().setUserId("not-a-uuid").build()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
        }

        @Test
        void getProfile_withEmptyUserId_returnsTheCallersOwnProfile() {
            // a blank user_id means "me" (UserGrpcMapper.parseOptionalUserId)
            GetProfileResponse response = userStub.getProfile(GetProfileRequest.newBuilder().setUserId("").build());

            assertThat(response.getUserId()).isEqualTo(callerUserId);
        }
    }

    // ================================================================
    // UpdateProfile
    // ================================================================

    @Nested
    class UpdateProfileTests {

        @Test
        void updateProfile_withValidUsername_returnsUpdatedProfile() {
            String email = uniqueEmail();
            LoginResponse login = registerAndLogin(email);
            String userId = login.getUser().getUserId();

            UpdateProfileResponse response = userStub.updateProfile(
                    UpdateProfileRequest.newBuilder()
                            .setUserId(userId)
                            .setUsername("updated_usr")
                            .build());

            assertThat(response.getUserId()).isEqualTo(userId);
            assertThat(response.getUsername()).isEqualTo("updated_usr");
        }

        @Test
        void updateProfile_withAllFields_returnsFullyUpdatedProfile() {
            String email = uniqueEmail();
            LoginResponse login = registerAndLogin(email);
            String userId = login.getUser().getUserId();

            UpdateProfileResponse response = userStub.updateProfile(
                    UpdateProfileRequest.newBuilder()
                            .setUserId(userId)
                            .setUsername("full_upd_usr")
                            .setFullName("Updated Full Name")
                            .setBio("Updated bio content")
                            .setAvatarUrl("https://cdn.example.com/new-avatar.png")
                            .build());

            assertThat(response.getUserId()).isEqualTo(userId);
            assertThat(response.getUsername()).isEqualTo("full_upd_usr");
            assertThat(response.getFullName()).isEqualTo("Updated Full Name");
            assertThat(response.getBio()).isEqualTo("Updated bio content");
            assertThat(response.getAvatarUrl()).isEqualTo("https://cdn.example.com/new-avatar.png");
        }

        @Test
        void updateProfile_withNoOptionalFields_returnsCurrentProfile() {
            String email = uniqueEmail();
            LoginResponse login = registerAndLogin(email);
            String userId = login.getUser().getUserId();

            // Request carries only user_id — no optional fields set
            UpdateProfileResponse response = userStub.updateProfile(
                    UpdateProfileRequest.newBuilder()
                            .setUserId(userId)
                            .build());

            assertThat(response.getUserId()).isEqualTo(userId);
        }

        @Test
        void updateProfile_withDuplicateUsername_throwsStatusAlreadyExists() {
            // Register two users; try to claim the first user's username from the second
            String email1 = uniqueEmail();
            String email2 = uniqueEmail();

            LoginResponse login1 = registerAndLogin(email1);
            LoginResponse login2 = registerAndLogin(email2);

            String username1 = login1.getUser().getUsername();
            String userId2   = login2.getUser().getUserId();

            assertThatThrownBy(() -> userStub.updateProfile(
                    UpdateProfileRequest.newBuilder()
                            .setUserId(userId2)
                            .setUsername(username1)
                            .build()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.ALREADY_EXISTS));
        }

        @Test
        void updateProfile_withNonExistentUserId_throwsStatusNotFound() {
            String randomId = UUID.randomUUID().toString();

            assertThatThrownBy(() -> userStub.updateProfile(
                    UpdateProfileRequest.newBuilder()
                            .setUserId(randomId)
                            .setFullName("Ghost User")
                            .build()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.NOT_FOUND));
        }

        @Test
        void updateProfile_withMalformedUserId_throwsStatusInvalidArgument() {
            assertThatThrownBy(() -> userStub.updateProfile(
                    UpdateProfileRequest.newBuilder()
                            .setUserId("not-a-uuid")
                            .setFullName("Test")
                            .build()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
        }

        @Test
        void updateProfile_withEmptyUserId_updatesTheCallersOwnProfile() {
            // a blank user_id means "me" (UserGrpcMapper.parseOptionalUserId)
            UpdateProfileResponse response = userStub.updateProfile(
                    UpdateProfileRequest.newBuilder()
                            .setUserId("")
                            .setFullName("Test")
                            .build());

            assertThat(response.getUserId()).isEqualTo(callerUserId);
            assertThat(response.getFullName()).isEqualTo("Test");
        }

        @Test
        void updateProfile_withBlankUsername_throwsStatusInvalidArgument() {
            String email = uniqueEmail();
            LoginResponse login = registerAndLogin(email);
            String userId = login.getUser().getUserId();

            assertThatThrownBy(() -> userStub.updateProfile(
                    UpdateProfileRequest.newBuilder()
                            .setUserId(userId)
                            .setUsername("   ")
                            .build()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
        }

        @Test
        void updateProfile_withTooLongFullName_throwsStatusInvalidArgument() {
            String email = uniqueEmail();
            LoginResponse login = registerAndLogin(email);
            String userId = login.getUser().getUserId();
            String longName = "A".repeat(256);

            assertThatThrownBy(() -> userStub.updateProfile(
                    UpdateProfileRequest.newBuilder()
                            .setUserId(userId)
                            .setFullName(longName)
                            .build()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .satisfies(ex -> assertThat(((StatusRuntimeException) ex).getStatus().getCode())
                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
        }
    }


}
