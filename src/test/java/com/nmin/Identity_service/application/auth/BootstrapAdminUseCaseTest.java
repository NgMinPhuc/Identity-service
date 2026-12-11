package com.nmin.Identity_service.application.auth;

import com.nmin.Identity_service.application.auth.command.BootstrapAdminCommand;
import com.nmin.Identity_service.application.auth.result.BootstrapAdminResult;
import com.nmin.Identity_service.application.auth.usecase.BootstrapAdminUseCase;
import com.nmin.Identity_service.application.user.service.UsernameGenerator;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.role.Role;
import com.nmin.Identity_service.domain.role.repository.RoleRepository;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.RoleNotFoundException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BootstrapAdminUseCaseTest {

    private static final UUID ADMIN_ROLE_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String HASH = "$2a$12$abcdefghijklmnopqrstuuabcdefghijklmnopqrstuvwxyz01234";
    private static final BootstrapAdminCommand COMMAND =
            new BootstrapAdminCommand("root@example.com", HASH, "Root Admin");

    @Mock
    AuthRepository authRepository;
    @Mock
    UserRepository userRepository;
    @Mock
    RoleRepository roleRepository;
    @Mock
    UsernameGenerator usernameGenerator;

    BootstrapAdminUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new BootstrapAdminUseCase(authRepository, userRepository, roleRepository, usernameGenerator);
    }

    @Test
    void creates_admin_with_admin_role_and_active_user_when_email_is_new() {
        UUID authId = UUID.randomUUID();
        when(authRepository.findByEmail("root@example.com")).thenReturn(Optional.empty());
        when(roleRepository.findByNames(List.of("ADMIN")))
                .thenReturn(List.of(new Role(ADMIN_ROLE_ID, "ADMIN", "admin", true)));
        when(usernameGenerator.generateFromEmail("root@example.com")).thenReturn("root");
        when(authRepository.save(any(Auth.class))).thenAnswer(inv -> {
            Auth saved = inv.getArgument(0);
            saved.setAuthId(authId);
            return saved;
        });

        assertThat(useCase.execute(COMMAND)).isEqualTo(BootstrapAdminResult.CREATED);

        ArgumentCaptor<Auth> auth = ArgumentCaptor.forClass(Auth.class);
        verify(authRepository).save(auth.capture());
        assertThat(auth.getValue().getEmail()).isEqualTo("root@example.com");
        assertThat(auth.getValue().getPasswordHash()).isEqualTo(HASH);
        assertThat(auth.getValue().getProvider()).isEqualTo("LOCAL");
        assertThat(auth.getValue().getRoleIds()).containsExactly(ADMIN_ROLE_ID);

        ArgumentCaptor<User> user = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(user.capture());
        assertThat(user.getValue().getAuthId()).isEqualTo(authId);
        assertThat(user.getValue().getUsername()).isEqualTo("root");
        assertThat(user.getValue().getFullName()).isEqualTo("Root Admin");
        assertThat(user.getValue().isActive()).isTrue();
    }

    @Test
    void does_nothing_when_email_is_already_an_admin() {
        Auth existing = Auth.create("root@example.com", HASH, "LOCAL", List.of(ADMIN_ROLE_ID));
        existing.setAuthId(UUID.randomUUID());
        when(authRepository.findByEmail("root@example.com")).thenReturn(Optional.of(existing));
        when(authRepository.findRoleNamesByAuthId(existing.getAuthId())).thenReturn(List.of("ADMIN"));

        assertThat(useCase.execute(COMMAND)).isEqualTo(BootstrapAdminResult.ALREADY_ADMIN);

        verify(authRepository, never()).save(any());
        verify(authRepository, never()).updateAuthRole(any(), any());
        verifyNoInteractions(userRepository);
    }

    @Test
    void does_not_promote_an_existing_non_admin_account() {
        Auth existing = Auth.create("root@example.com", "other-hash", "LOCAL", List.of());
        existing.setAuthId(UUID.randomUUID());
        when(authRepository.findByEmail("root@example.com")).thenReturn(Optional.of(existing));
        when(authRepository.findRoleNamesByAuthId(existing.getAuthId())).thenReturn(List.of("USER"));

        assertThat(useCase.execute(COMMAND)).isEqualTo(BootstrapAdminResult.EXISTING_NOT_PROMOTED);

        verify(authRepository, never()).save(any());
        verify(authRepository, never()).updateAuthRole(any(), any());
        verify(authRepository, never()).updatePasswordHash(any(), any());
        verifyNoInteractions(userRepository);
    }

    @Test
    void fails_when_admin_role_is_not_seeded() {
        when(authRepository.findByEmail("root@example.com")).thenReturn(Optional.empty());
        when(roleRepository.findByNames(List.of("ADMIN"))).thenReturn(List.of());

        assertThatThrownBy(() -> useCase.execute(COMMAND)).isInstanceOf(RoleNotFoundException.class);

        verify(authRepository, never()).save(any());
    }

    @Test
    void rejects_invalid_email_before_touching_the_database() {
        assertThatThrownBy(() -> useCase.execute(new BootstrapAdminCommand("not-an-email", HASH, "Admin")))
                .isInstanceOf(IdentityException.class);

        verifyNoInteractions(authRepository, userRepository, roleRepository);
    }

    @Test
    void maskEmail_keeps_first_letter_and_domain_only() {
        assertThat(BootstrapAdminUseCase.maskEmail("alice@example.com")).isEqualTo("a***@example.com");
        assertThat(BootstrapAdminUseCase.maskEmail("no-at-sign")).isEqualTo("***");
    }

    @Test
    void command_toString_never_contains_the_hash_or_email() {
        assertThat(COMMAND.toString()).doesNotContain(HASH).doesNotContain("root@example.com");
    }
}
