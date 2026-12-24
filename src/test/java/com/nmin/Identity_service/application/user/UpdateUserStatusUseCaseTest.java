package com.nmin.Identity_service.application.user;

import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.application.user.command.Caller;
import com.nmin.Identity_service.application.user.command.UpdateUserStatusCommand;
import com.nmin.Identity_service.application.user.result.UpdateUserStatusResult;
import com.nmin.Identity_service.application.user.usecase.UpdateUserStatusUseCase;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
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
class UpdateUserStatusUseCaseTest {

    @Mock
    UserRepository userRepository;
    @Mock
    AuthRepository authRepository;
    @Mock
    TokenVersionGateway tokenVersionGateway;
    @Mock
    RefreshTokenGateway refreshTokenGateway;

    UpdateUserStatusUseCase useCase;

    private final UUID adminId = UUID.randomUUID();
    private final UUID otherAdminId = UUID.randomUUID();
    private User otherAdmin;

    @BeforeEach
    void setUp() {
        useCase = new UpdateUserStatusUseCase(userRepository, authRepository, tokenVersionGateway, refreshTokenGateway);

        otherAdmin = User.create(UUID.randomUUID(), "admin2@example.com", "admin2", "Admin Two");
        otherAdmin.setUserId(otherAdminId);
        otherAdmin.setRole(null);
        otherAdmin.setStatus("ACTIVE");
    }

    @Test
    void execute_whenAdminDisablesSelf_throwsCannotDisableOwnAccount() {
        UpdateUserStatusCommand command = new UpdateUserStatusCommand(Caller.admin(adminId), adminId, "INACTIVE");

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOfSatisfying(IdentityException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.CANNOT_DISABLE_OWN_ACCOUNT));

        verify(userRepository, never()).save(any());
        verify(tokenVersionGateway, never()).increment(any());
    }

    @Test
    void execute_whenDisablingLastActiveAdmin_throwsLastActiveAdmin() {
        when(userRepository.findById(otherAdminId)).thenReturn(Optional.of(otherAdmin));
        when(authRepository.findRoleNamesByAuthId(otherAdmin.getAuthId())).thenReturn(List.of("ADMIN"));
        when(userRepository.countActiveAdminsForUpdate()).thenReturn(1L);

        UpdateUserStatusCommand command = new UpdateUserStatusCommand(Caller.admin(adminId), otherAdminId, "INACTIVE");

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOfSatisfying(IdentityException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.LAST_ACTIVE_ADMIN));

        verify(userRepository, never()).save(any());
    }

    @Test
    void execute_whenDisablingAdminWithAnotherActiveAdmin_succeeds() {
        when(userRepository.findById(otherAdminId)).thenReturn(Optional.of(otherAdmin));
        when(authRepository.findRoleNamesByAuthId(otherAdmin.getAuthId())).thenReturn(List.of("ADMIN"));
        when(userRepository.countActiveAdminsForUpdate()).thenReturn(2L);
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UpdateUserStatusResult result = useCase.execute(
                new UpdateUserStatusCommand(Caller.admin(adminId), otherAdminId, "INACTIVE"));

        assertThat(result.status()).isEqualTo("INACTIVE");
        verify(tokenVersionGateway).increment(otherAdminId);
        verify(refreshTokenGateway).revokeAll(otherAdminId);
    }
}
