package com.nmin.Identity_service.api.grpc.user;


import com.nmin.Identity_service.api.grpc.CallerContext;
import com.nmin.Identity_service.application.user.command.DeleteAccountCommand;
import com.nmin.Identity_service.application.user.usecase.DeleteAccountUseCase;
import com.nmin.Identity_service.application.user.usecase.GetProfileUseCase;
import com.nmin.Identity_service.application.user.usecase.UpdateProfileUseCase;

import com.nmin.identity.grpc.DeleteAccountRequest;
import com.nmin.identity.grpc.DeleteAccountResponse;
import com.nmin.identity.grpc.GetProfileRequest;
import com.nmin.identity.grpc.GetProfileResponse;
import com.nmin.identity.grpc.UpdateProfileRequest;
import com.nmin.identity.grpc.UpdateProfileResponse;
import com.nmin.identity.grpc.UserServiceGrpc;
import io.grpc.stub.StreamObserver;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.grpc.server.service.GrpcService;

@GrpcService
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UserGrpcService extends UserServiceGrpc.UserServiceImplBase {

    GetProfileUseCase getProfileUseCase;
    UpdateProfileUseCase updateProfileUseCase;
    DeleteAccountUseCase deleteAccountUseCase;
    UserGrpcMapper mapper;

    @Override
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('user:read_profile')")
    public void getProfile(GetProfileRequest request, StreamObserver<GetProfileResponse> responseObserver) {
        GetProfileResponse response = mapper.toResponse(getProfileUseCase.execute(mapper.toCommand(request)));
        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    @Override
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('user:update_profile')")
    public void updateProfile(UpdateProfileRequest request, StreamObserver<UpdateProfileResponse> responseObserver) {
        UpdateProfileResponse response = mapper.toUpdateResponse(updateProfileUseCase.execute(mapper.toUpdateCommand(request)));
        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    @Override
    @org.springframework.security.access.prepost.PreAuthorize("isAuthenticated()")
    public void deleteAccount(DeleteAccountRequest request, StreamObserver<DeleteAccountResponse> responseObserver) {
        deleteAccountUseCase.execute(new DeleteAccountCommand(
                CallerContext.current().userId(), request.getPassword()));
        responseObserver.onNext(DeleteAccountResponse.newBuilder()
                .setMessage("Account deleted successfully")
                .build());
        responseObserver.onCompleted();
    }

}
