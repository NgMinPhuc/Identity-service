package com.nmin.Identity_service.api.grpc.shared;

import com.ngminphuc.interview.proto.identity.RegisterRequest;
import com.ngminphuc.interview.proto.identity.RegisterResponse;
import com.nmin.Identity_service.application.auth.command.LoginCommand;
import com.nmin.Identity_service.application.auth.command.RegisterCommand;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.result.RegisterResult;
import com.nmin.Identity_service.application.auth.usecase.GetJwksUseCase;
import com.nmin.Identity_service.application.auth.usecase.IssueServiceTokenUseCase;
import com.nmin.Identity_service.application.auth.usecase.LoginUseCase;
import com.nmin.Identity_service.application.auth.usecase.RefreshTokenUseCase;
import com.nmin.Identity_service.application.auth.usecase.RegisterUseCase;
import com.nmin.Identity_service.application.user.service.UsernameGenerator;
import com.nmin.Identity_service.application.user.usecase.DeleteAccountUseCase;
import com.nmin.Identity_service.application.user.usecase.GetProfileUseCase;
import com.nmin.Identity_service.application.user.usecase.ListUsersUseCase;
import com.nmin.Identity_service.application.user.usecase.UpdateProfileUseCase;
import com.nmin.Identity_service.application.user.usecase.UpdateUserRoleUseCase;
import com.nmin.Identity_service.application.user.usecase.UpdateUserStatusUseCase;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.role.repository.RoleRepository;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SharedIdentityGrpcServiceTest {

    @Mock RegisterUseCase registerUseCase;
    @Mock LoginUseCase loginUseCase;
    @Mock RefreshTokenUseCase refreshTokenUseCase;
    @Mock RefreshTokenGateway refreshTokenGateway;
    @Mock GetProfileUseCase getProfileUseCase;
    @Mock UpdateProfileUseCase updateProfileUseCase;
    @Mock ListUsersUseCase listUsersUseCase;
    @Mock UpdateUserRoleUseCase updateUserRoleUseCase;
    @Mock UpdateUserStatusUseCase updateUserStatusUseCase;
    @Mock DeleteAccountUseCase deleteAccountUseCase;
    @Mock GetJwksUseCase getJwksUseCase;
    @Mock IssueServiceTokenUseCase issueServiceTokenUseCase;
    @Mock UserRepository userRepository;
    @Mock AuthRepository authRepository;
    @Mock RoleRepository roleRepository;
    @Mock UsernameGenerator usernameGenerator;
    @Mock StreamObserver<RegisterResponse> responseObserver;

    SharedIdentityGrpcService service;

    @BeforeEach
    void setUp() {
        service = new SharedIdentityGrpcService(
                registerUseCase, loginUseCase, refreshTokenUseCase, refreshTokenGateway,
                getProfileUseCase, updateProfileUseCase, listUsersUseCase, updateUserRoleUseCase,
                updateUserStatusUseCase, deleteAccountUseCase, getJwksUseCase, issueServiceTokenUseCase,
                userRepository, authRepository, roleRepository, usernameGenerator,
                new SharedIdentityGrpcMapper());
    }

    @Test
    void register_whenAutoLoginFails_throwsAccountCreatedLoginFailed() {
        when(usernameGenerator.generateFromEmail("new@example.com")).thenReturn("new_user");
        when(registerUseCase.execute(any(RegisterCommand.class)))
                .thenReturn(new RegisterResult(UUID.randomUUID(), "new@example.com", "new_user", "ok"));
        when(loginUseCase.execute(any(LoginCommand.class)))
                .thenThrow(new RuntimeException("transient login failure"));

        RegisterRequest request = RegisterRequest.newBuilder()
                .setEmail("new@example.com")
                .setPassword("SecurePass1!")
                .setDisplayName("New User")
                .build();

        assertThatThrownBy(() -> service.register(request, responseObserver))
                .isInstanceOfSatisfying(IdentityException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.ACCOUNT_CREATED_LOGIN_FAILED);
                    assertThat(e.getMessage()).contains("Account created");
                });
    }
}
