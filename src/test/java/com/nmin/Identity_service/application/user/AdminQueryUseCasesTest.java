package com.nmin.Identity_service.application.user;

import com.nmin.Identity_service.application.user.command.GetUserCommand;
import com.nmin.Identity_service.application.user.command.ListPermissionsCommand;
import com.nmin.Identity_service.application.user.command.ListRolesCommand;
import com.nmin.Identity_service.application.user.result.GetUserResult;
import com.nmin.Identity_service.application.user.result.ListPermissionsResult;
import com.nmin.Identity_service.application.user.result.ListRolesResult;
import com.nmin.Identity_service.application.user.usecase.GetUserUseCase;
import com.nmin.Identity_service.application.user.usecase.ListPermissionsUseCase;
import com.nmin.Identity_service.application.user.usecase.ListRolesUseCase;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.permission.Permission;
import com.nmin.Identity_service.domain.permission.repository.PermissionRepository;
import com.nmin.Identity_service.domain.role.Role;
import com.nmin.Identity_service.domain.role.repository.RoleRepository;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.UserDomainException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminQueryUseCasesTest {

    @Mock
    UserRepository userRepository;

    @Mock
    AuthRepository authRepository;

    @Mock
    RoleRepository roleRepository;

    @Mock
    PermissionRepository permissionRepository;

    private final UUID roleId = UUID.randomUUID();
    private final UUID permissionId = UUID.randomUUID();

    // ---------------- ListRoles ----------------

    @Test
    void listRoles_returnsPagedRolesFromPort() {
        when(roleRepository.findAllActive(1, 20)).thenReturn(List.of(new Role(roleId, "ADMIN", "Administrator", true)));
        when(roleRepository.countActive()).thenReturn(21L);

        ListRolesResult result = new ListRolesUseCase(roleRepository).execute(new ListRolesCommand(1, 20));

        assertThat(result.totalCount()).isEqualTo(21L);
        assertThat(result.roles()).singleElement().satisfies(r -> {
            assertThat(r.roleId()).isEqualTo(roleId);
            assertThat(r.name()).isEqualTo("ADMIN");
            assertThat(r.isSystem()).isTrue();
        });
    }

    @Test
    void listRoles_withSizeAboveCap_throwsInvalidPageSize() {
        ListRolesUseCase useCase = new ListRolesUseCase(roleRepository);

        assertThatThrownBy(() -> useCase.execute(new ListRolesCommand(0, 101)))
                .isInstanceOfSatisfying(UserDomainException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.INVALID_PAGE_SIZE));
        verify(roleRepository, never()).findAllActive(anyInt(), anyInt());
    }

    @Test
    void listRoles_withNegativePage_throwsInvalidPageNumber() {
        ListRolesUseCase useCase = new ListRolesUseCase(roleRepository);

        assertThatThrownBy(() -> useCase.execute(new ListRolesCommand(-1, 10)))
                .isInstanceOfSatisfying(UserDomainException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.INVALID_PAGE_NUMBER));
    }

    // ---------------- ListPermissions ----------------

    @Test
    void listPermissions_trimsResourceFilterAndPagesThroughPort() {
        when(permissionRepository.findAllActive("user", 0, 10))
                .thenReturn(List.of(new Permission(permissionId, "user:read_profile", "Read", "user", "read_profile")));
        when(permissionRepository.countActive("user")).thenReturn(1L);

        ListPermissionsResult result = new ListPermissionsUseCase(permissionRepository)
                .execute(new ListPermissionsCommand(0, 10, "  user "));

        assertThat(result.totalCount()).isEqualTo(1L);
        assertThat(result.permissions()).singleElement()
                .satisfies(p -> assertThat(p.name()).isEqualTo("user:read_profile"));
    }

    @Test
    void listPermissions_withBlankFilter_queriesAllResources() {
        when(permissionRepository.findAllActive(null, 0, 10)).thenReturn(List.of());
        when(permissionRepository.countActive(null)).thenReturn(0L);

        ListPermissionsResult result = new ListPermissionsUseCase(permissionRepository)
                .execute(new ListPermissionsCommand(0, 10, "   "));

        assertThat(result.permissions()).isEmpty();
    }

    @Test
    void listPermissions_withZeroSize_throwsInvalidPageSize() {
        ListPermissionsUseCase useCase = new ListPermissionsUseCase(permissionRepository);

        assertThatThrownBy(() -> useCase.execute(new ListPermissionsCommand(0, 0, null)))
                .isInstanceOfSatisfying(UserDomainException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.INVALID_PAGE_SIZE));
        verify(permissionRepository, never()).findAllActive(any(), anyInt(), anyInt());
    }

    // ---------------- GetUser ----------------

    @Test
    void getUser_resolvesRoleAndPermissionMetadataThroughPorts() {
        UUID userId = UUID.randomUUID();
        UUID authId = UUID.randomUUID();
        User user = User.create(authId, "user@example.com", "user123", "Test User");
        user.setUserId(userId);
        Auth auth = Auth.create("user@example.com", "hash", "LOCAL", List.of());
        auth.setAuthId(authId);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(authRepository.findById(authId)).thenReturn(Optional.of(auth));
        when(authRepository.findRoleNamesByAuthId(authId)).thenReturn(List.of("USER"));
        when(authRepository.findPermissionNamesByAuthId(authId)).thenReturn(List.of("user:read_profile"));
        when(roleRepository.findByNames(List.of("USER"))).thenReturn(List.of(new Role(roleId, "USER", "d", true)));
        when(permissionRepository.findByNames(List.of("user:read_profile")))
                .thenReturn(List.of(new Permission(permissionId, "user:read_profile", "d", "user", "read_profile")));

        GetUserResult result = new GetUserUseCase(userRepository, authRepository, roleRepository, permissionRepository)
                .execute(new GetUserCommand(userId));

        assertThat(result.userId()).isEqualTo(userId);
        assertThat(result.roles()).singleElement().satisfies(r -> assertThat(r.name()).isEqualTo("USER"));
        assertThat(result.permissions()).singleElement()
                .satisfies(p -> assertThat(p.name()).isEqualTo("user:read_profile"));
    }

    @Test
    void getUser_whenUserMissing_throwsUserNotFound() {
        UUID userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.empty());
        GetUserUseCase useCase = new GetUserUseCase(userRepository, authRepository, roleRepository, permissionRepository);

        assertThatThrownBy(() -> useCase.execute(new GetUserCommand(userId))).isInstanceOf(UserNotFoundException.class);
    }
}
