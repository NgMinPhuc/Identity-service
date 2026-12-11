package com.nmin.Identity_service.application.user;

import com.nmin.Identity_service.application.user.command.Caller;
import com.nmin.Identity_service.application.user.command.GetProfileCommand;
import com.nmin.Identity_service.application.user.result.GetProfileResult;
import com.nmin.Identity_service.application.user.usecase.GetProfileUseCase;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GetProfileUseCaseTest {

    @Mock
    UserRepository userRepository;

    @Mock
    AuthRepository authRepository;

    GetProfileUseCase useCase;

    private final UUID userId = UUID.randomUUID();
    private final UUID authId = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        useCase = new GetProfileUseCase(userRepository, authRepository);

        user = User.create(authId, "user@example.com", "jdoe", "John Doe");
        user.setUserId(userId);
        user.setStatus("ACTIVE");
        user.setAvatarUrl("https://example.com/avatar.png");
        user.setBio("A short bio");
        user.setCreatedAt(LocalDateTime.of(2026, 1, 15, 10, 0));
    }

    @Test
    void execute_withValidUserId_returnsProfileWithRolesAndPermissions() {
        List<String> roles       = List.of("USER");
        List<String> permissions = List.of("user:read_profile", "interview:create");

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(authRepository.findRoleNamesByAuthId(authId)).thenReturn(roles);
        when(authRepository.findPermissionNamesByAuthId(authId)).thenReturn(permissions);

        GetProfileResult result = useCase.execute(new GetProfileCommand(Caller.user(userId), userId));

        assertThat(result.userId()).isEqualTo(userId);
        assertThat(result.email()).isEqualTo("user@example.com");
        assertThat(result.username()).isEqualTo("jdoe");
        assertThat(result.fullName()).isEqualTo("John Doe");
        assertThat(result.avatarUrl()).isEqualTo("https://example.com/avatar.png");
        assertThat(result.bio()).isEqualTo("A short bio");
        assertThat(result.status()).isEqualTo("ACTIVE");
        assertThat(result.roles()).containsExactly("USER");
        assertThat(result.permissions()).containsExactly("user:read_profile", "interview:create");
        assertThat(result.createdAt()).isEqualTo(LocalDateTime.of(2026, 1, 15, 10, 0));
    }

    @Test
    void execute_whenUserNotFound_throwsUserNotFoundException() {
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new GetProfileCommand(Caller.user(userId), userId)))
                .isInstanceOf(UserNotFoundException.class);

        verify(authRepository, never()).findRoleNamesByAuthId(any());
        verify(authRepository, never()).findPermissionNamesByAuthId(any());
    }

    @Test
    void execute_whenUserIsSoftDeleted_throwsUserNotFoundException() {
        User deletedUser = User.create(authId, "user@example.com", "jdoe", "John Doe");
        deletedUser.setUserId(userId);
        deletedUser.setDeletedAt(LocalDateTime.now());

        when(userRepository.findById(userId)).thenReturn(Optional.of(deletedUser));

        assertThatThrownBy(() -> useCase.execute(new GetProfileCommand(Caller.user(userId), userId)))
                .isInstanceOf(UserNotFoundException.class);

        verify(authRepository, never()).findRoleNamesByAuthId(any());
        verify(authRepository, never()).findPermissionNamesByAuthId(any());
    }

    @Test
    void execute_withUserHavingNoRoles_returnsProfileWithEmptyLists() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(authRepository.findRoleNamesByAuthId(authId)).thenReturn(List.of());
        when(authRepository.findPermissionNamesByAuthId(authId)).thenReturn(List.of());

        GetProfileResult result = useCase.execute(new GetProfileCommand(Caller.user(userId), userId));

        assertThat(result.userId()).isEqualTo(userId);
        assertThat(result.roles()).isEmpty();
        assertThat(result.permissions()).isEmpty();
    }

    @Test
    void execute_verifyAuthRepositoryReceivesCorrectAuthId() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(authRepository.findRoleNamesByAuthId(authId)).thenReturn(List.of("USER"));
        when(authRepository.findPermissionNamesByAuthId(authId)).thenReturn(List.of());

        useCase.execute(new GetProfileCommand(Caller.user(userId), userId));

        verify(authRepository).findRoleNamesByAuthId(authId);
        verify(authRepository).findPermissionNamesByAuthId(authId);
    }

    @Test
    void execute_doesNotModifyAnyState() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(authRepository.findRoleNamesByAuthId(authId)).thenReturn(List.of("USER"));
        when(authRepository.findPermissionNamesByAuthId(authId)).thenReturn(List.of());

        useCase.execute(new GetProfileCommand(Caller.user(userId), userId));

        verify(userRepository, never()).save(any());
    }

    @Test
    void execute_withNullUserId_returnsCallersOwnProfile() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(authRepository.findRoleNamesByAuthId(authId)).thenReturn(List.of("USER"));
        when(authRepository.findPermissionNamesByAuthId(authId)).thenReturn(List.of());

        GetProfileResult result = useCase.execute(new GetProfileCommand(Caller.user(userId), null));

        assertThat(result.userId()).isEqualTo(userId);
    }

    @Test
    void execute_whenNonAdminTargetsAnotherUser_throwsPermissionDenied() {
        UUID otherUserId = UUID.randomUUID();

        assertThatThrownBy(() -> useCase.execute(new GetProfileCommand(Caller.user(userId), otherUserId)))
                .isInstanceOfSatisfying(IdentityException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.PERMISSION_DENIED));

        verify(userRepository, never()).findById(any());
    }

    @Test
    void execute_whenAdminTargetsAnotherUser_returnsThatProfile() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(authRepository.findRoleNamesByAuthId(authId)).thenReturn(List.of("USER"));
        when(authRepository.findPermissionNamesByAuthId(authId)).thenReturn(List.of());

        GetProfileResult result = useCase.execute(new GetProfileCommand(Caller.admin(UUID.randomUUID()), userId));

        assertThat(result.userId()).isEqualTo(userId);
    }
}
