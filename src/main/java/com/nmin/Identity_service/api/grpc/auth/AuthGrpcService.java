package com.nmin.Identity_service.api.grpc.auth;

import com.nmin.Identity_service.application.auth.usecase.LoginUseCase;
import com.nmin.Identity_service.application.auth.usecase.LogoutUseCase;
import com.nmin.Identity_service.application.auth.usecase.ChangePasswordUseCase;
import com.nmin.Identity_service.application.auth.usecase.RefreshTokenUseCase;
import com.nmin.Identity_service.application.auth.usecase.RegisterUseCase;
import com.nmin.identity.grpc.AuthServiceGrpc;
import com.nmin.identity.grpc.ChangePasswordRequest;
import com.nmin.identity.grpc.ChangePasswordResponse;
import com.nmin.identity.grpc.LoginRequest;
import com.nmin.identity.grpc.LoginResponse;
import com.nmin.identity.grpc.LogoutRequest;
import com.nmin.identity.grpc.LogoutResponse;
import com.nmin.identity.grpc.RefreshTokenRequest;
import com.nmin.identity.grpc.RefreshTokenResponse;
import com.nmin.identity.grpc.RegisterRequest;
import com.nmin.identity.grpc.RegisterResponse;
import io.grpc.stub.StreamObserver;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.grpc.server.service.GrpcService;

@GrpcService
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AuthGrpcService extends AuthServiceGrpc.AuthServiceImplBase {

    RegisterUseCase registerUseCase;
    LoginUseCase loginUseCase;
    RefreshTokenUseCase refreshTokenUseCase;
    LogoutUseCase logoutUseCase;
    ChangePasswordUseCase changePasswordUseCase;
    AuthGrpcMapper mapper;

    @Override
    public void register(RegisterRequest request, StreamObserver<RegisterResponse> responseObserver) {
        RegisterResponse response = mapper.toResponse(registerUseCase.execute(mapper.toCommand(request)));
        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    @Override
    public void login(LoginRequest request, StreamObserver<LoginResponse> responseObserver) {
        LoginResponse response = mapper.toResponse(loginUseCase.execute(mapper.toCommand(request)));
        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    @Override
    public void refreshToken(RefreshTokenRequest request, StreamObserver<RefreshTokenResponse> responseObserver) {
        RefreshTokenResponse response = mapper.toResponse(refreshTokenUseCase.execute(mapper.toCommand(request)));
        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    @Override
    public void logout(LogoutRequest request, StreamObserver<LogoutResponse> responseObserver) {
        logoutUseCase.execute(mapper.toCommand(request));
        responseObserver.onNext(mapper.toLogoutResponse("Logged out successfully"));
        responseObserver.onCompleted();
    }

    @Override
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('user:change_password')")
    public void changePassword(ChangePasswordRequest request, StreamObserver<ChangePasswordResponse> responseObserver) {
        changePasswordUseCase.execute(mapper.toChangePasswordCommand(request));
        responseObserver.onNext(ChangePasswordResponse.newBuilder()
                .setMessage("Password changed successfully")
                .build());
        responseObserver.onCompleted();
    }
}
