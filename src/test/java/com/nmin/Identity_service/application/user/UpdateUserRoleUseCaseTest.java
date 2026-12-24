package com.nmin.Identity_service.application.user;

import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.application.user.command.Caller;
import com.nmin.Identity_service.application.user.command.UpdateUserRoleCommand;
import com.nmin.Identity_service.application.user.result.UpdateUserRoleResult;
import com.nmin.Identity_service.application.user.usecase.UpdateUserRoleUseCase;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.role.Role;
import com.nmin.Identity_service.domain.role.repository.RoleRepository;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.RoleNotFoundException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
class UpdateUserRoleUseCaseTest {

    @Mock
    UserRepository userRepository;

    @Mock
    AuthRepository authRepository;

    @Mock
    RoleRepository roleRepository;

    @Mock
    TokenVersionGateway tokenVersionGateway;

    @Mock
    RefreshTokenGateway refreshTokenGateway;

    UpdateUserRoleUseCase useCase;

    private final UUID adminId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID authId = UUID.randomUUID();
    private final UUID adminRoleId = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private final Caller admin = Caller.admin(adminId);
    private User activeUser;

    @BeforeEach
    void setUp() {
        useCase = new UpdateUserRoleUseCase(userRepository, authRepository, roleRepository,
                tokenVersionGateway, refreshTokenGateway);

        activeUser = User.create(authId, "user@example.com", "testuser", "Test User");
        activeUser.setUserId(userId);
        activeUser.setStatus("ACTIVE");
    }

    // ================================================================
    // Happy path
    // ================================================================

    @Test
    void execute_withExistingUserAndRoleId_updatesRoleSyncsAuthRoleAndRevokesTokens() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));
        when(roleRepository.findById(adminRoleId))
                .thenReturn(Optional.of(new Role(adminRoleId, "ADMIN", "Administrator", true)));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UpdateUserRoleResult result = useCase.execute(new UpdateUserRoleCommand(admin, userId, adminRoleId));

        assertThat(result.userId()).isEqualTo(userId);
        assertThat(result.role()).isEqualTo("ADMIN");
        assertThat(result.updatedAt()).isNotNull();
        verify(userRepository).save(activeUser);
        verify(authRepository).updateAuthRole(authId, adminRoleId);
        verify(tokenVersionGateway).increment(userId);
        verify(refreshTokenGateway).revokeAll(userId);
    }

    // ================================================================
    // Self change (k)
    // ================================================================

    @Test
    void execute_whenAdminChangesOwnRole_throwsAndChangesNothing() {
        UpdateUserRoleCommand command = new UpdateUserRoleCommand(admin, adminId, UUID.randomUUID());

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOfSatisfying(IdentityException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.CANNOT_CHANGE_OWN_ROLE));

        verify(userRepository, never()).findById(any());
        verify(authRepository, never()).updateAuthRole(any(), any());
        verify(tokenVersionGateway, never()).increment(any());
        verify(refreshTokenGateway, never()).revokeAll(any());
    }

    // ================================================================
    // Input validation
    // ================================================================

    @Test
    void execute_withNullUserId_throwsIdentityException() {
        UpdateUserRoleCommand command = new UpdateUserRoleCommand(admin, null, adminRoleId);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("user_id is required");

        verify(userRepository, never()).save(any());
    }

    @Test
    void execute_withNullRoleId_throwsIdentityException() {
        UpdateUserRoleCommand command = new UpdateUserRoleCommand(admin, userId, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdentityException.class)
                .hasMessageContaining("role_id is required");

        verify(userRepository, never()).save(any());
    }

    @Test
    void execute_withoutCaller_throwsInvalidTokenException() {
        UpdateUserRoleCommand command = new UpdateUserRoleCommand(null, userId, adminRoleId);

        assertThatThrownBy(() -> useCase.execute(command)).isInstanceOf(InvalidTokenException.class);

        verify(userRepository, never()).save(any());
    }

    // ================================================================
    // Repository lookup
    // ================================================================

    @Test
    void execute_withNonExistentUserId_throwsUserNotFoundException() {
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new UpdateUserRoleCommand(admin, userId, adminRoleId)))
                .isInstanceOf(UserNotFoundException.class);

        verify(userRepository, never()).save(any());
    }

    @Test
    void execute_withUnknownRoleId_throwsRoleNotFoundAndChangesNothing() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));
        when(roleRepository.findById(adminRoleId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new UpdateUserRoleCommand(admin, userId, adminRoleId)))
                .isInstanceOf(RoleNotFoundException.class);

        verify(userRepository, never()).save(any());
        verify(authRepository, never()).updateAuthRole(any(), any());
        verify(tokenVersionGateway, never()).increment(any());
        verify(refreshTokenGateway, never()).revokeAll(any());
    }

    @Test
    void execute_whenDemotingLastActiveAdmin_throwsLastActiveAdmin() {
        UUID userRoleId = UUID.fromString("00000000-0000-0000-0000-000000000002");
        activeUser.setRole(null);
        when(userRepository.findById(userId)).thenReturn(Optional.of(activeUser));
        when(roleRepository.findById(userRoleId))
                .thenReturn(Optional.of(new Role(userRoleId, "USER", "Candidate", true)));
        when(authRepository.findRoleNamesByAuthId(authId)).thenReturn(List.of("ADMIN"));
        when(userRepository.countActiveAdminsForUpdate()).thenReturn(1L);

        assertThatThrownBy(() -> useCase.execute(new UpdateUserRoleCommand(admin, userId, userRoleId)))
                .isInstanceOfSatisfying(IdentityException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.LAST_ACTIVE_ADMIN));

        verify(userRepository, never()).save(any());
        verify(authRepository, never()).updateAuthRole(any(), any());
    }
}
