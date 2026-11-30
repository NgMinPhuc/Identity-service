package com.nmin.Identity_service.api.grpc.shared;

import com.ngminphuc.interview.proto.identity.DeleteAccountRequest;
import com.ngminphuc.interview.proto.identity.DeleteAccountResponse;
import com.ngminphuc.interview.proto.identity.DisableUserRequest;
import com.ngminphuc.interview.proto.identity.DisableUserResponse;
import com.ngminphuc.interview.proto.identity.EnableUserRequest;
import com.ngminphuc.interview.proto.identity.EnableUserResponse;
import com.ngminphuc.interview.proto.identity.GetJwksRequest;
import com.ngminphuc.interview.proto.identity.GetJwksResponse;
import com.ngminphuc.interview.proto.identity.GetMeRequest;
import com.ngminphuc.interview.proto.identity.GetMeResponse;
import com.ngminphuc.interview.proto.identity.IdentityServiceGrpc;
import com.ngminphuc.interview.proto.identity.IssueServiceTokenRequest;
import com.ngminphuc.interview.proto.identity.IssueServiceTokenResponse;
import com.ngminphuc.interview.proto.identity.ListUsersRequest;
import com.ngminphuc.interview.proto.identity.ListUsersResponse;
import com.ngminphuc.interview.proto.identity.LoginRequest;
import com.ngminphuc.interview.proto.identity.LoginResponse;
import com.ngminphuc.interview.proto.identity.LogoutRequest;
import com.ngminphuc.interview.proto.identity.LogoutResponse;
import com.ngminphuc.interview.proto.identity.RefreshRequest;
import com.ngminphuc.interview.proto.identity.RefreshResponse;
import com.ngminphuc.interview.proto.identity.RegisterRequest;
import com.ngminphuc.interview.proto.identity.RegisterResponse;
import com.ngminphuc.interview.proto.identity.SetRoleRequest;
import com.ngminphuc.interview.proto.identity.SetRoleResponse;
import com.ngminphuc.interview.proto.identity.UpdateProfileRequest;
import com.ngminphuc.interview.proto.identity.UpdateProfileResponse;
import com.ngminphuc.interview.proto.identity.User;
import com.nmin.Identity_service.api.grpc.CallerContext;
import com.nmin.Identity_service.application.auth.command.IssueServiceTokenCommand;
import com.nmin.Identity_service.application.auth.command.LoginCommand;
import com.nmin.Identity_service.application.auth.command.RefreshTokenCommand;
import com.nmin.Identity_service.application.auth.command.RegisterCommand;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.result.IssueServiceTokenResult;
import com.nmin.Identity_service.application.auth.result.LoginResult;
import com.nmin.Identity_service.application.auth.result.TokenResult;
import com.nmin.Identity_service.application.auth.usecase.GetJwksUseCase;
import com.nmin.Identity_service.application.auth.usecase.IssueServiceTokenUseCase;
import com.nmin.Identity_service.application.auth.usecase.LoginUseCase;
import com.nmin.Identity_service.application.auth.usecase.RefreshTokenUseCase;
import com.nmin.Identity_service.application.auth.usecase.RegisterUseCase;
import com.nmin.Identity_service.application.user.command.DeleteAccountCommand;
import com.nmin.Identity_service.application.user.command.GetProfileCommand;
import com.nmin.Identity_service.application.user.command.ListUsersCommand;
import com.nmin.Identity_service.application.user.command.UpdateProfileCommand;
import com.nmin.Identity_service.application.user.command.UpdateUserRoleCommand;
import com.nmin.Identity_service.application.user.command.UpdateUserStatusCommand;
import com.nmin.Identity_service.application.user.result.ListUsersResult;
import com.nmin.Identity_service.application.user.usecase.DeleteAccountUseCase;
import com.nmin.Identity_service.application.user.usecase.GetProfileUseCase;
import com.nmin.Identity_service.application.user.usecase.ListUsersUseCase;
import com.nmin.Identity_service.application.user.usecase.UpdateProfileUseCase;
import com.nmin.Identity_service.application.user.usecase.UpdateUserRoleUseCase;
import com.nmin.Identity_service.application.user.usecase.UpdateUserStatusUseCase;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.role.Role;
import com.nmin.Identity_service.domain.role.repository.RoleRepository;
import com.nmin.Identity_service.domain.user.exception.RoleNotFoundException;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import io.grpc.stub.StreamObserver;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.grpc.server.service.GrpcService;
import org.springframework.security.access.prepost.PreAuthorize;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * gRPC adapter implementing the shared {@code identity.IdentityService} contract from
 * {@code Interview-proto}, delegating to existing application use cases.
 */
@GrpcService
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SharedIdentityGrpcService extends IdentityServiceGrpc.IdentityServiceImplBase {

    RegisterUseCase registerUseCase;
    LoginUseCase loginUseCase;
    RefreshTokenUseCase refreshTokenUseCase;
    RefreshTokenGateway refreshTokenGateway;
    GetProfileUseCase getProfileUseCase;
    UpdateProfileUseCase updateProfileUseCase;
    ListUsersUseCase listUsersUseCase;
    UpdateUserRoleUseCase updateUserRoleUseCase;
    UpdateUserStatusUseCase updateUserStatusUseCase;
    DeleteAccountUseCase deleteAccountUseCase;
    GetJwksUseCase getJwksUseCase;
    IssueServiceTokenUseCase issueServiceTokenUseCase;

    UserRepository userRepository;
    AuthRepository authRepository;
    RoleRepository roleRepository;
    SharedIdentityGrpcMapper mapper;

    @Override
    public void register(RegisterRequest request, StreamObserver<RegisterResponse> responseObserver) {
        String username = generateUniqueUsername(request.getEmail());
        registerUseCase.execute(new RegisterCommand(
                request.getEmail(),
                request.getPassword(),
                username,
                request.getDisplayName()));

        LoginResult loginResult = loginUseCase.execute(new LoginCommand(request.getEmail(), request.getPassword()));
        User user = loadUserProto(loginResult.userId());

        responseObserver.onNext(RegisterResponse.newBuilder()
                .setUser(user)
                .setTokens(mapper.toTokenPair(
                        loginResult.accessToken(),
                        loginResult.refreshToken(),
                        loginResult.expiresIn(),
                        loginResult.tokenType()))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void login(LoginRequest request, StreamObserver<LoginResponse> responseObserver) {
        LoginResult result = loginUseCase.execute(new LoginCommand(request.getEmail(), request.getPassword()));
        User user = loadUserProto(result.userId());

        responseObserver.onNext(LoginResponse.newBuilder()
                .setUser(user)
                .setTokens(mapper.toTokenPair(
                        result.accessToken(),
                        result.refreshToken(),
                        result.expiresIn(),
                        result.tokenType()))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void refresh(RefreshRequest request, StreamObserver<RefreshResponse> responseObserver) {
        TokenResult result = refreshTokenUseCase.execute(new RefreshTokenCommand(request.getRefreshToken()));
        responseObserver.onNext(RefreshResponse.newBuilder()
                .setTokens(mapper.toTokenPair(
                        result.accessToken(),
                        result.refreshToken(),
                        result.expiresIn(),
                        "Bearer"))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public void logout(LogoutRequest request, StreamObserver<LogoutResponse> responseObserver) {
        if (request.getRefreshToken().isBlank()) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED, "Refresh token is required");
        }
        refreshTokenGateway.revoke(request.getRefreshToken().trim(), CallerContext.current().userId());
        responseObserver.onNext(LogoutResponse.getDefaultInstance());
        responseObserver.onCompleted();
    }

    @Override
    @PreAuthorize("hasAuthority('user:read_profile')")
    public void getMe(GetMeRequest request, StreamObserver<GetMeResponse> responseObserver) {
        var profile = getProfileUseCase.execute(new GetProfileCommand(CallerContext.current(), null));
        User user = loadUserProto(profile.userId());
        responseObserver.onNext(GetMeResponse.newBuilder().setUser(user).build());
        responseObserver.onCompleted();
    }

    @Override
    @PreAuthorize("hasAuthority('user:update_profile')")
    public void updateProfile(UpdateProfileRequest request, StreamObserver<UpdateProfileResponse> responseObserver) {
        var result = updateProfileUseCase.execute(new UpdateProfileCommand(
                CallerContext.current(),
                null,
                null,
                request.hasDisplayName() ? request.getDisplayName() : null,
                null,
                null));
        User user = loadUserProto(result.userId());
        responseObserver.onNext(UpdateProfileResponse.newBuilder().setUser(user).build());
        responseObserver.onCompleted();
    }

    @Override
    @PreAuthorize("hasAuthority('admin:list_users')")
    public void listUsers(ListUsersRequest request, StreamObserver<ListUsersResponse> responseObserver) {
        ListUsersCommand command = mapper.toListUsersCommand(request);
        ListUsersResult result = listUsersUseCase.execute(command);
        responseObserver.onNext(mapper.toListUsersResponse(result, command.page(), command.size()));
        responseObserver.onCompleted();
    }

    @Override
    @PreAuthorize("hasAuthority('admin:manage_roles')")
    public void setRole(SetRoleRequest request, StreamObserver<SetRoleResponse> responseObserver) {
        UUID userId = mapper.requireUuid(request.getUserId(), "user_id");
        String roleName = mapper.mapRoleToDomain(request.getRole());
        Role role = roleRepository.findByNames(List.of(roleName)).stream()
                .findFirst()
                .orElseThrow(RoleNotFoundException::new);

        updateUserRoleUseCase.execute(new UpdateUserRoleCommand(CallerContext.current(), userId, role.roleId()));
        User user = loadUserProto(userId);
        responseObserver.onNext(SetRoleResponse.newBuilder().setUser(user).build());
        responseObserver.onCompleted();
    }

    @Override
    @PreAuthorize("hasAuthority('admin:update_user')")
    public void disableUser(DisableUserRequest request, StreamObserver<DisableUserResponse> responseObserver) {
        UUID userId = mapper.requireUuid(request.getUserId(), "user_id");
        updateUserStatusUseCase.execute(new UpdateUserStatusCommand(userId, "INACTIVE"));
        User user = loadUserProto(userId);
        responseObserver.onNext(DisableUserResponse.newBuilder().setUser(user).build());
        responseObserver.onCompleted();
    }

    @Override
    @PreAuthorize("hasAuthority('admin:update_user')")
    public void enableUser(EnableUserRequest request, StreamObserver<EnableUserResponse> responseObserver) {
        UUID userId = mapper.requireUuid(request.getUserId(), "user_id");
        updateUserStatusUseCase.execute(new UpdateUserStatusCommand(userId, "ACTIVE"));
        User user = loadUserProto(userId);
        responseObserver.onNext(EnableUserResponse.newBuilder().setUser(user).build());
        responseObserver.onCompleted();
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public void deleteAccount(DeleteAccountRequest request, StreamObserver<DeleteAccountResponse> responseObserver) {
        deleteAccountUseCase.execute(new DeleteAccountCommand(
                CallerContext.current().userId(), request.getPassword()));
        responseObserver.onNext(DeleteAccountResponse.newBuilder()
                .setDeletedAt(mapper.toTimestamp(Instant.now()))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void getJwks(GetJwksRequest request, StreamObserver<GetJwksResponse> responseObserver) {
        List<com.ngminphuc.interview.proto.identity.Jwk> keys = mapper.parseJwks(getJwksUseCase.execute());
        responseObserver.onNext(GetJwksResponse.newBuilder().addAllKeys(keys).build());
        responseObserver.onCompleted();
    }

    @Override
    public void issueServiceToken(IssueServiceTokenRequest request,
                                  StreamObserver<IssueServiceTokenResponse> responseObserver) {
        IssueServiceTokenResult result = issueServiceTokenUseCase.execute(
                new IssueServiceTokenCommand(request.getClientId(), request.getClientSecret()));
        responseObserver.onNext(IssueServiceTokenResponse.newBuilder()
                .setAccessToken(result.accessToken())
                .setExpiresAt(mapper.toTimestamp(Instant.now().plusSeconds(result.expiresIn())))
                .setTokenType(result.tokenType())
                .build());
        responseObserver.onCompleted();
    }

    private User loadUserProto(UUID userId) {
        com.nmin.Identity_service.domain.user.User user = userRepository.findById(userId)
                .orElseThrow(UserNotFoundException::new);
        List<String> roles = authRepository.findRoleNamesByAuthId(user.getAuthId());
        return mapper.toUser(user, roles);
    }

    private String generateUniqueUsername(String email) {
        String local = email == null ? "user" : email.split("@", 2)[0];
        String sanitized = local.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        if (sanitized.length() < 3) {
            sanitized = (sanitized + "_user").substring(0, Math.max(3, Math.min(sanitized.length() + 5, 40)));
        }
        if (sanitized.length() > 40) {
            sanitized = sanitized.substring(0, 40);
        }
        String candidate = sanitized;
        int suffix = 1;
        while (userRepository.findByUsername(candidate).isPresent()) {
            candidate = sanitized + "_" + suffix++;
        }
        return candidate;
    }
}
