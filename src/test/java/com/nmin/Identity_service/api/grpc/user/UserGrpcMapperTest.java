package com.nmin.Identity_service.api.grpc.user;

import com.nmin.Identity_service.application.user.command.GetProfileCommand;
import com.nmin.Identity_service.application.user.command.UpdateProfileCommand;
import com.nmin.Identity_service.application.user.result.GetProfileResult;
import com.nmin.Identity_service.application.user.result.UpdateProfileResult;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.identity.grpc.GetProfileRequest;
import com.nmin.identity.grpc.GetProfileResponse;
import com.nmin.identity.grpc.UpdateProfileRequest;
import com.nmin.identity.grpc.UpdateProfileResponse;
import com.nmin.identity.grpc.UserStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class UserGrpcMapperTest {

    UserGrpcMapper mapper;
    
    private final String principalId = UUID.randomUUID().toString();

    @BeforeEach
    void setUp() {
        mapper = new UserGrpcMapper();
        authenticate(List.of());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAsAdmin() {
        authenticate(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    private void authenticate(List<SimpleGrantedAuthority> authorities) {
        SecurityContext ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(new UsernamePasswordAuthenticationToken(principalId, null, authorities));
        SecurityContextHolder.setContext(ctx);
    }

    // ================================================================
    // toCommand — UUID parsing and validation
    // ================================================================

    @Nested
    class ToCommandTests {

        @Test
        void toCommand_withValidUuid_returnsCommandWithParsedUuidAndCaller() {
            GetProfileRequest request = GetProfileRequest.newBuilder()
                    .setUserId(principalId)
                    .build();

            GetProfileCommand command = mapper.toCommand(request);

            assertThat(command.userId().toString()).isEqualTo(principalId);
            assertThat(command.caller().userId().toString()).isEqualTo(principalId);
            assertThat(command.caller().admin()).isFalse();
        }

        @Test
        void toCommand_withEmptyUserId_leavesTargetNullSoUseCaseFallsBackToCaller() {
            GetProfileCommand command = mapper.toCommand(GetProfileRequest.newBuilder().setUserId("").build());

            assertThat(command.userId()).isNull();
            assertThat(command.caller().userId().toString()).isEqualTo(principalId);
        }

        @Test
        void toCommand_withBlankUserId_leavesTargetNull() {
            GetProfileCommand command = mapper.toCommand(GetProfileRequest.newBuilder().setUserId("   ").build());

            assertThat(command.userId()).isNull();
        }

        @Test
        void toCommand_withOtherUserId_passesItThroughWithoutOwnershipCheck() {
            UUID other = UUID.randomUUID();

            GetProfileCommand command = mapper.toCommand(
                    GetProfileRequest.newBuilder().setUserId(other.toString()).build());

            // ownership is the use case's job (ProfileAccessPolicy), not the mapper's
            assertThat(command.userId()).isEqualTo(other);
        }

        @Test
        void toCommand_withAdminAuthority_marksCallerAsAdmin() {
            authenticateAsAdmin();

            GetProfileCommand command = mapper.toCommand(GetProfileRequest.newBuilder().build());

            assertThat(command.caller().admin()).isTrue();
        }

        @Test
        void toCommand_withMalformedUuid_throwsValidationErrorForAnyCaller() {
            GetProfileRequest request = GetProfileRequest.newBuilder()
                    .setUserId("not-a-uuid")
                    .build();

            assertThatThrownBy(() -> mapper.toCommand(request))
                    .isInstanceOfSatisfying(IdentityException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.VALIDATION_FAILED))
                    .hasMessageContaining("user_id must be a valid UUID");
        }

        @Test
        void toCommand_withPartialUuid_throwsIdentityException() {
            authenticateAsAdmin();

            GetProfileRequest request = GetProfileRequest.newBuilder()
                    .setUserId("12345678-1234-1234")
                    .build();

            assertThatThrownBy(() -> mapper.toCommand(request))
                    .isInstanceOf(IdentityException.class)
                    .hasMessageContaining("user_id must be a valid UUID");
        }

        @Test
        void toCommand_withoutAuthentication_throwsInvalidTokenException() {
            SecurityContextHolder.clearContext();

            assertThatThrownBy(() -> mapper.toCommand(GetProfileRequest.newBuilder().build()))
                    .isInstanceOf(InvalidTokenException.class);
        }
    }

    // ================================================================
    // toResponse — Status mapping
    // ================================================================

    @Nested
    class StatusMappingTests {

        @Test
        void toResponse_withActiveStatus_mapsToUserStatusActive() {
            GetProfileResponse response = mapper.toResponse(buildResult("ACTIVE"));

            assertThat(response.getStatus()).isEqualTo(UserStatus.USER_STATUS_ACTIVE);
        }

        @Test
        void toResponse_withInactiveStatus_mapsToUserStatusInactive() {
            GetProfileResponse response = mapper.toResponse(buildResult("INACTIVE"));

            assertThat(response.getStatus()).isEqualTo(UserStatus.USER_STATUS_INACTIVE);
        }

        @Test
        void toResponse_withBannedStatus_mapsToUserStatusBanned() {
            GetProfileResponse response = mapper.toResponse(buildResult("BANNED"));

            assertThat(response.getStatus()).isEqualTo(UserStatus.USER_STATUS_BANNED);
        }

        @Test
        void toResponse_withUnknownStatus_mapsToUserStatusUnspecified() {
            GetProfileResponse response = mapper.toResponse(buildResult("SUSPENDED"));

            assertThat(response.getStatus()).isEqualTo(UserStatus.USER_STATUS_UNSPECIFIED);
        }

        @Test
        void toResponse_withNullStatus_mapsToUserStatusUnspecified() {
            GetProfileResponse response = mapper.toResponse(buildResult(null));

            assertThat(response.getStatus()).isEqualTo(UserStatus.USER_STATUS_UNSPECIFIED);
        }
    }

    // ================================================================
    // toResponse — Field mapping and null safety
    // ================================================================

    @Nested
    class FieldMappingTests {

        @Test
        void toResponse_withAllFieldsPresent_mapsAllFieldsCorrectly() {
            UUID id = UUID.randomUUID();
            LocalDateTime createdAt = LocalDateTime.of(2026, 1, 15, 10, 0);
            GetProfileResult result = new GetProfileResult(
                    id, "u@x.com", "jdoe", "John Doe",
                    "https://avatar.url", "A bio", "ACTIVE",
                    List.of("USER"), List.of("user:read_profile"), createdAt);

            GetProfileResponse response = mapper.toResponse(result);

            assertThat(response.getUserId()).isEqualTo(id.toString());
            assertThat(response.getEmail()).isEqualTo("u@x.com");
            assertThat(response.getUsername()).isEqualTo("jdoe");
            assertThat(response.getFullName()).isEqualTo("John Doe");
            assertThat(response.getAvatarUrl()).isEqualTo("https://avatar.url");
            assertThat(response.getBio()).isEqualTo("A bio");
            assertThat(response.getStatus()).isEqualTo(UserStatus.USER_STATUS_ACTIVE);
            assertThat(response.getRolesList()).containsExactly("USER");
            assertThat(response.getPermissionsList()).containsExactly("user:read_profile");
            assertThat(response.getCreatedAt()).isEqualTo(createdAt.toString());
        }

        @Test
        void toResponse_withNullOptionalFields_buildsResponseWithoutNpe() {
            GetProfileResult result = new GetProfileResult(
                    UUID.randomUUID(), null, null, null,
                    null, null, "ACTIVE",
                    List.of(), List.of(), null);

            GetProfileResponse response = mapper.toResponse(result);

            assertThat(response.getEmail()).isEmpty();
            assertThat(response.getUsername()).isEmpty();
            assertThat(response.getFullName()).isEmpty();
            assertThat(response.getAvatarUrl()).isEmpty();
            assertThat(response.getBio()).isEmpty();
            assertThat(response.getCreatedAt()).isEmpty();
        }

        @Test
        void toResponse_withEmptyRolesAndPermissions_buildsResponseSuccessfully() {
            GetProfileResult result = new GetProfileResult(
                    UUID.randomUUID(), "u@x.com", "jdoe", "John Doe",
                    null, null, "ACTIVE",
                    List.of(), List.of(), LocalDateTime.now());

            GetProfileResponse response = mapper.toResponse(result);

            assertThat(response.getRolesList()).isEmpty();
            assertThat(response.getPermissionsList()).isEmpty();
        }
    }

    // ================================================================
    // UpdateProfile — toUpdateCommand and toUpdateResponse
    // ================================================================

    @Nested
    class UpdateProfileMappingTests {

        @Test
        void toUpdateCommand_withValidUuidAndNoOptionalFields_returnsCommandWithNulls() {
            UpdateProfileRequest request = UpdateProfileRequest.newBuilder()
                    .setUserId(principalId)
                    .build();

            UpdateProfileCommand command = mapper.toUpdateCommand(request);

            assertThat(command.userId().toString()).isEqualTo(principalId);
            assertThat(command.username()).isNull();
            assertThat(command.fullName()).isNull();
            assertThat(command.bio()).isNull();
            assertThat(command.avatarUrl()).isNull();
        }

        @Test
        void toUpdateCommand_withAllOptionalFieldsSet_returnsFullyPopulatedCommand() {
            UpdateProfileRequest request = UpdateProfileRequest.newBuilder()
                    .setUserId(principalId)
                    .setUsername("new_user")
                    .setFullName("New Full Name")
                    .setBio("A new bio")
                    .setAvatarUrl("https://example.com/avatar.png")
                    .build();

            UpdateProfileCommand command = mapper.toUpdateCommand(request);

            assertThat(command.userId().toString()).isEqualTo(principalId);
            assertThat(command.username()).isEqualTo("new_user");
            assertThat(command.fullName()).isEqualTo("New Full Name");
            assertThat(command.bio()).isEqualTo("A new bio");
            assertThat(command.avatarUrl()).isEqualTo("https://example.com/avatar.png");
        }

        @Test
        void toUpdateCommand_withEmptyUserId_leavesTargetNullAndSetsCaller() {
            UpdateProfileRequest request = UpdateProfileRequest.newBuilder()
                    .setUserId("")
                    .build();

            UpdateProfileCommand command = mapper.toUpdateCommand(request);
            assertThat(command.userId()).isNull();
            assertThat(command.caller().userId().toString()).isEqualTo(principalId);
        }

        @Test
        void toUpdateCommand_withOtherUserId_passesItThroughWithoutOwnershipCheck() {
            UUID other = UUID.randomUUID();

            UpdateProfileCommand command = mapper.toUpdateCommand(
                    UpdateProfileRequest.newBuilder().setUserId(other.toString()).build());

            assertThat(command.userId()).isEqualTo(other);
        }

        @Test
        void toUpdateCommand_withMalformedUuid_throwsIdentityException() {
            UpdateProfileRequest request = UpdateProfileRequest.newBuilder()
                    .setUserId("not-a-real-uuid")
                    .build();

            assertThatThrownBy(() -> mapper.toUpdateCommand(request))
                    .isInstanceOf(IdentityException.class)
                    .hasMessageContaining("user_id must be a valid UUID");
        }

        @Test
        void toUpdateResponse_withAllFieldsPresent_mapsAllFields() {
            UUID id = UUID.randomUUID();
            LocalDateTime updatedAt = LocalDateTime.of(2026, 6, 15, 12, 30, 0);
            UpdateProfileResult result = new UpdateProfileResult(
                    id, "user@example.com", "jdoe", "John Doe",
                    "https://example.com/avatar.png", "A great bio", updatedAt);

            UpdateProfileResponse response = mapper.toUpdateResponse(result);

            assertThat(response.getUserId()).isEqualTo(id.toString());
            assertThat(response.getEmail()).isEqualTo("user@example.com");
            assertThat(response.getUsername()).isEqualTo("jdoe");
            assertThat(response.getFullName()).isEqualTo("John Doe");
            assertThat(response.getAvatarUrl()).isEqualTo("https://example.com/avatar.png");
            assertThat(response.getBio()).isEqualTo("A great bio");
            // updatedAt must be UTC ISO-8601 offset string
            String expectedUpdatedAt = updatedAt.atOffset(ZoneOffset.UTC).toString();
            assertThat(response.getUpdatedAt()).isEqualTo(expectedUpdatedAt);
        }

        @Test
        void toUpdateResponse_withNullOptionalFields_omitsThoseFields() {
            UUID id = UUID.randomUUID();
            UpdateProfileResult result = new UpdateProfileResult(
                    id, null, null, null, null, null, LocalDateTime.now());

            UpdateProfileResponse response = mapper.toUpdateResponse(result);

            assertThat(response.getUserId()).isEqualTo(id.toString());
            assertThat(response.getEmail()).isEmpty();
            assertThat(response.getUsername()).isEmpty();
            assertThat(response.getFullName()).isEmpty();
            assertThat(response.getAvatarUrl()).isEmpty();
            assertThat(response.getBio()).isEmpty();
        }

        @Test
        void toUpdateResponse_withNullUpdatedAt_omitsUpdatedAt() {
            UUID id = UUID.randomUUID();
            UpdateProfileResult result = new UpdateProfileResult(
                    id, "user@example.com", "jdoe", "John Doe",
                    "https://example.com/avatar.png", "A bio", null);

            UpdateProfileResponse response = mapper.toUpdateResponse(result);

            assertThat(response.getUpdatedAt()).isEmpty();
        }
    }

    // ----------------------------------------------------------------
    // helper
    // ----------------------------------------------------------------

    private GetProfileResult buildResult(String status) {
        return new GetProfileResult(
                UUID.randomUUID(), "u@x.com", "jdoe", "John Doe",
                "https://avatar.url", "A bio", status,
                List.of("USER"), List.of("user:read_profile"), LocalDateTime.now());
    }
}
