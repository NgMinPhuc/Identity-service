package com.nmin.Identity_service.application.user;

import com.nmin.Identity_service.application.user.command.ListUsersCommand;
import com.nmin.Identity_service.application.user.result.ListUsersResult;
import com.nmin.Identity_service.application.user.usecase.ListUsersUseCase;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.UserDomainException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ListUsersUseCaseTest {

    @Mock
    UserRepository userRepository;
    @Mock
    AuthRepository authRepository;

    ListUsersUseCase useCase;

    private final UUID authId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        useCase = new ListUsersUseCase(userRepository, authRepository);
    }

    @Test
    void execute_whenValidCommand_returnsPaginatedUsers() {
        User user1 = User.create(authId, "alice@example.com", "alice", "Alice");
        user1.setUserId(UUID.randomUUID());
        user1.setStatus("ACTIVE");

        User user2 = User.create(UUID.randomUUID(), "bob@example.com", "bob", "Bob");
        user2.setUserId(UUID.randomUUID());
        user2.setStatus("INACTIVE");

        when(userRepository.findAllUsers(0, 10, null, null)).thenReturn(List.of(user1, user2));
        when(userRepository.countUsers(null, null)).thenReturn(2L);
        when(authRepository.findRoleNamesByAuthIds(List.of(authId, user2.getAuthId())))
                .thenReturn(Map.of(authId, List.of("ADMIN"), user2.getAuthId(), List.of("USER")));

        ListUsersResult result = useCase.execute(new ListUsersCommand(0, 10, null, null));

        assertThat(result.users()).hasSize(2);
        assertThat(result.totalCount()).isEqualTo(2L);
        assertThat(result.users().get(0).userId()).isEqualTo(user1.getUserId());
        assertThat(result.users().get(0).username()).isEqualTo("alice");
        assertThat(result.users().get(0).email()).isEqualTo("alice@example.com");
        assertThat(result.users().get(0).fullName()).isEqualTo("Alice");
        assertThat(result.users().get(0).status()).isEqualTo("ACTIVE");
        assertThat(result.users().get(0).roles()).containsExactly("ADMIN");
        assertThat(result.users().get(1).roles()).containsExactly("USER");
    }

    @Test
    void execute_whenNoUsersExist_returnsEmptyList() {
        when(userRepository.findAllUsers(0, 10, null, null)).thenReturn(List.of());
        when(userRepository.countUsers(null, null)).thenReturn(0L);

        ListUsersResult result = useCase.execute(new ListUsersCommand(0, 10, null, null));

        assertThat(result.users()).isEmpty();
        assertThat(result.totalCount()).isEqualTo(0L);
    }

    @Test
    void execute_whenSizeIsZero_throwsUserDomainException() {
        ListUsersCommand command = new ListUsersCommand(0, 0, null, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(UserDomainException.class);

        verify(userRepository, never()).findAllUsers(anyInt(), anyInt(), any(), any());
        verify(userRepository, never()).countUsers(any(), any());
    }

    @Test
    void execute_whenSizeIsNegative_throwsUserDomainException() {
        ListUsersCommand command = new ListUsersCommand(0, -5, null, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(UserDomainException.class);

        verify(userRepository, never()).findAllUsers(anyInt(), anyInt(), any(), any());
        verify(userRepository, never()).countUsers(any(), any());
    }

    @Test
    void execute_whenSizeExceedsMax_throwsInvalidPageSize() {
        ListUsersCommand command = new ListUsersCommand(0, 101, null, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOfSatisfying(UserDomainException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.INVALID_PAGE_SIZE));

        verify(userRepository, never()).findAllUsers(anyInt(), anyInt(), any(), any());
    }

    @Test
    void execute_whenSizeIsExactlyMax_isAccepted() {
        when(userRepository.findAllUsers(0, 100, null, null)).thenReturn(List.of());
        when(userRepository.countUsers(null, null)).thenReturn(0L);

        ListUsersResult result = useCase.execute(new ListUsersCommand(0, 100, null, null));

        assertThat(result.users()).isEmpty();
    }

    @Test
    void execute_whenPageIsNegative_throwsInvalidPageNumber() {
        ListUsersCommand command = new ListUsersCommand(-1, 10, null, null);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOfSatisfying(UserDomainException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.INVALID_PAGE_NUMBER));

        verify(userRepository, never()).findAllUsers(anyInt(), anyInt(), any(), any());
    }
}
