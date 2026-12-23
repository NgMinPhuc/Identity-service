package com.nmin.Identity_service.application.user;

import com.nmin.Identity_service.application.user.command.Caller;
import com.nmin.Identity_service.application.user.command.UpdateProfileCommand;
import com.nmin.Identity_service.application.user.result.UpdateProfileResult;
import com.nmin.Identity_service.application.user.usecase.UpdateProfileUseCase;
import com.nmin.Identity_service.domain.auth.exception.AccountSuspendedException;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.domain.user.exception.UsernameAlreadyExistsException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;


@ExtendWith(MockitoExtension.class)
class UpdateProfileUseCaseTest {

    @Mock
    private UserRepository userRepository;


    private UpdateProfileUseCase useCase;

    private final UUID userId = UUID.randomUUID();
    private final UUID authId = UUID.randomUUID();
    private User activeUser;

    @BeforeEach
    void setUp() {
        useCase = new UpdateProfileUseCase(userRepository);

        activeUser = User.create(authId, "user@example.com", "original_user", "Original Name");
        activeUser.setUserId(userId);
        activeUser.setStatus("ACTIVE");
        activeUser.setAvatarUrl("https://example.com/avatar.png");
        activeUser.setBio("Original bio");
        activeUser.setUpdatedAt(LocalDateTime.of(2026, 1, 15, 10, 0));
    }

    // ================================================================
    // Happy path
    // ================================================================

    @Test
    void execute_withAllFieldsProvided_returnsUpdatedResult() {
        UpdateProfileCommand command = new UpdateProfileCommand(
                Caller.user(userId), userId, "new_username", "New Full Name", "New bio text", "https://new.url/avatar.png");

        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));
        when(userRepository.findByUsername("new_username")).thenReturn(Optional.empty());
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UpdateProfileResult result = useCase.execute(command);

        assertThat(result.userId()).isEqualTo(userId);
        assertThat(result.username()).isEqualTo("new_username");
        assertThat(result.fullName()).isEqualTo("New Full Name");
        assertThat(result.bio()).isEqualTo("New bio text");
        assertThat(result.avatarUrl()).isEqualTo("https://new.url/avatar.png");
    }

    @Test
    void execute_withOnlyUsername_updatesOnlyUsername() {
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, "only_name", null, null, null);

        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));
        when(userRepository.findByUsername("only_name")).thenReturn(Optional.empty());
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UpdateProfileResult result = useCase.execute(command);

        assertThat(result.username()).isEqualTo("only_name");
        assertThat(result.fullName()).isEqualTo("Original Name");
        assertThat(result.bio()).isEqualTo("Original bio");
        assertThat(result.avatarUrl()).isEqualTo("https://example.com/avatar.png");
    }

    // ================================================================
    // Input validation — userId
    // ================================================================

    @Test
    void execute_withoutCaller_throwsInvalidTokenException() {
        UpdateProfileCommand command = new UpdateProfileCommand(null, userId, "some_user", null, null, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(InvalidTokenException.class);

        verify(userRepository, never()).findById(any());
    }

    @Test
    void execute_withNullUserId_updatesCallersOwnProfile() {
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), null, null, "Self Name", null, null);

        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UpdateProfileResult result = useCase.execute(command);

        assertThat(result.userId()).isEqualTo(userId);
        assertThat(result.fullName()).isEqualTo("Self Name");
    }

    @Test
    void execute_whenNonAdminTargetsAnotherUser_throwsPermissionDenied() {
        UpdateProfileCommand command = new UpdateProfileCommand(
                Caller.user(userId), UUID.randomUUID(), null, "Hacked", null, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOfSatisfying(IdentityException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.PERMISSION_DENIED));

        verify(userRepository, never()).findById(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void execute_whenAdminTargetsAnotherUser_updatesThatUser() {
        UUID adminId = UUID.randomUUID();
        UpdateProfileCommand command = new UpdateProfileCommand(
                Caller.admin(adminId), userId, null, "By Admin", null, null);

        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UpdateProfileResult result = useCase.execute(command);

        assertThat(result.userId()).isEqualTo(userId);
        assertThat(result.fullName()).isEqualTo("By Admin");
    }

    // ================================================================
    // Input validation — username
    // ================================================================

    @Test
    void execute_withBlankUsername_throwsIdentityException() {
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, "   ", null, null, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("username must not be blank");
    }

    @Test
    void execute_withTooShortUsername_throwsIdentityException() {
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, "ab", null, null, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("username must be 3-50 characters");
    }

    @Test
    void execute_withTooLongUsername_throwsIdentityException() {
        String fiftyOneChars = "a".repeat(51);
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, fiftyOneChars, null, null, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("username must be 3-50 characters");
    }

    @Test
    void execute_withUsernameContainingSpecialChars_throwsIdentityException() {
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, "user@name", null, null, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("username must be 3-50 characters");
    }

    // ================================================================
    // Input validation — fullName
    // ================================================================

    @Test
    void execute_withBlankFullName_throwsIdentityException() {
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, null, "  ", null, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("full_name must not be blank");
    }

    @Test
    void execute_withFullNameExceeding255Chars_throwsIdentityException() {
        String longName = "A".repeat(256);
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, null, longName, null, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("full_name must not exceed 255 characters");
    }

    @Test
    void execute_withNulInFullName_throwsIdentityException() {
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, null, "Alice\u0000Smith", null, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("full_name must not contain control characters");
    }

    // ================================================================
    // Input validation — avatarUrl
    // ================================================================

    @Test
    void execute_withBlankAvatarUrl_throwsIdentityException() {
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, null, null, null, "  ");

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("avatar_url must not be blank");
    }

    @Test
    void execute_withAvatarUrlExceeding500Chars_throwsIdentityException() {
        String longUrl = "https://example.com/" + "x".repeat(490);
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, null, null, null, longUrl);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("avatar_url must not exceed 500 characters");
    }

    // ================================================================
    // Input validation — bio
    // ================================================================

    @Test
    void execute_withBioExceeding1000Chars_throwsIdentityException() {
        String longBio = "B".repeat(1001);
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, null, null, longBio, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("bio must not exceed 1000 characters");
    }

    // ================================================================
    // Repository lookups
    // ================================================================

    @Test
    void execute_withNonExistentUserId_throwsUserNotFoundException() {
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, "valid_usr", null, null, null);

        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void execute_withSoftDeletedUser_throwsUserNotFoundException() {
        activeUser.setDeletedAt(LocalDateTime.now());
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, "valid_usr", null, null, null);

        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void execute_withBannedUser_throwsAccountSuspendedException() {
        activeUser.setStatus("BANNED");
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, "valid_usr", null, null, null);

        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(AccountSuspendedException.class);
    }

    @Test
    void execute_withInactiveUser_throwsAccountSuspendedException() {
        activeUser.setStatus("INACTIVE");
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, "valid_usr", null, null, null);

        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(AccountSuspendedException.class);
    }

    // ================================================================
    // Username conflict checks
    // ================================================================

    @Test
    void execute_withDuplicateUsername_throwsUsernameAlreadyExistsException() {
        UUID otherId = UUID.randomUUID();
        User otherUser = User.create(UUID.randomUUID(), "other@example.com", "taken_name", "Other User");
        otherUser.setUserId(otherId);

        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, "taken_name", null, null, null);

        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));
        when(userRepository.findByUsername("taken_name")).thenReturn(Optional.of(otherUser));

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(UsernameAlreadyExistsException.class);
    }

    @Test
    void execute_withSameUsernameAsSelf_updatesSuccessfully() {
        // The existing username belongs to this same user — no conflict
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, "original_user", null, null, null);

        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));
        when(userRepository.findByUsername("original_user")).thenReturn(Optional.of(activeUser));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UpdateProfileResult result = useCase.execute(command);

        assertThat(result.username()).isEqualTo("original_user");
    }

    // ================================================================
    // No-op / side-effect checks
    // ================================================================

    @Test
    void execute_withNoFieldsProvided_returnsExistingUserWithoutSave() {
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, null, null, null, null);

        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));

        UpdateProfileResult result = useCase.execute(command);

        assertThat(result.userId()).isEqualTo(userId);
        verify(userRepository, never()).save(any());
    }

    @Test
    void execute_withValidUpdate_callsSaveOnRepository() {
        UpdateProfileCommand command = new UpdateProfileCommand(Caller.user(userId), userId, null, "Updated Name", null, null);

        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        useCase.execute(command);

        verify(userRepository).save(activeUser);
    }
}
