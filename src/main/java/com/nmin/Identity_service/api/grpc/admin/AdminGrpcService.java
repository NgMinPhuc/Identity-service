package com.nmin.Identity_service.api.grpc.admin;

import com.nmin.Identity_service.application.user.command.GetUserCommand;
import com.nmin.Identity_service.application.user.command.ListPermissionsCommand;
import com.nmin.Identity_service.application.user.command.ListRolesCommand;
import com.nmin.Identity_service.application.user.command.ListUsersCommand;
import com.nmin.Identity_service.application.user.command.UpdateUserRoleCommand;
import com.nmin.Identity_service.application.user.command.UpdateUserStatusCommand;
import com.nmin.Identity_service.application.user.result.GetUserResult;
import com.nmin.Identity_service.application.user.result.ListPermissionsResult;
import com.nmin.Identity_service.application.user.result.ListRolesResult;
import com.nmin.Identity_service.application.user.result.ListUsersResult;
import com.nmin.Identity_service.application.user.result.UpdateUserRoleResult;
import com.nmin.Identity_service.application.user.result.UpdateUserStatusResult;
import com.nmin.Identity_service.application.user.usecase.GetUserUseCase;
import com.nmin.Identity_service.application.user.usecase.ListPermissionsUseCase;
import com.nmin.Identity_service.application.user.usecase.ListRolesUseCase;
import com.nmin.Identity_service.application.user.usecase.ListUsersUseCase;
import com.nmin.Identity_service.application.user.usecase.UpdateUserRoleUseCase;
import com.nmin.Identity_service.application.user.usecase.UpdateUserStatusUseCase;
import com.nmin.identity.grpc.AdminServiceGrpc;
import com.nmin.identity.grpc.GetUserRequest;
import com.nmin.identity.grpc.GetUserResponse;
import com.nmin.identity.grpc.ListPermissionsRequest;
import com.nmin.identity.grpc.ListPermissionsResponse;
import com.nmin.identity.grpc.ListRolesRequest;
import com.nmin.identity.grpc.ListRolesResponse;
import com.nmin.identity.grpc.ListUsersRequest;
import com.nmin.identity.grpc.ListUsersResponse;
import com.nmin.identity.grpc.UpdateUserRoleRequest;
import com.nmin.identity.grpc.UpdateUserRoleResponse;
import com.nmin.identity.grpc.UpdateUserStatusRequest;
import com.nmin.identity.grpc.UpdateUserStatusResponse;
import io.grpc.stub.StreamObserver;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.grpc.server.service.GrpcService;

@Slf4j
@GrpcService
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AdminGrpcService extends AdminServiceGrpc.AdminServiceImplBase {

    ListUsersUseCase listUsersUseCase;
    GetUserUseCase getUserUseCase;
    UpdateUserRoleUseCase updateUserRoleUseCase;
    UpdateUserStatusUseCase updateUserStatusUseCase;
    ListRolesUseCase listRolesUseCase;
    ListPermissionsUseCase listPermissionsUseCase;
    AdminGrpcMapper mapper;

    @Override
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('admin:list_users')")
    public void listUsers(ListUsersRequest request, StreamObserver<ListUsersResponse> responseObserver) {
        ListUsersCommand command = mapper.toCommand(request);
        ListUsersResult result = listUsersUseCase.execute(command);
        responseObserver.onNext(mapper.toResponse(result, request.getPage(), request.getSize()));
        responseObserver.onCompleted();
    }

    @Override
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('admin:list_users')")
    public void getUser(GetUserRequest request, StreamObserver<GetUserResponse> responseObserver) {
        GetUserCommand command = mapper.toGetUserCommand(request);
        GetUserResult result = getUserUseCase.execute(command);
        responseObserver.onNext(mapper.toGetUserResponse(result));
        responseObserver.onCompleted();
    }

    @Override
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('admin:manage_roles')")
    public void updateUserRole(UpdateUserRoleRequest request, StreamObserver<UpdateUserRoleResponse> responseObserver) {
        UpdateUserRoleCommand command = mapper.toUpdateUserRoleCommand(request);
        UpdateUserRoleResult result = updateUserRoleUseCase.execute(command);
        responseObserver.onNext(mapper.toUpdateUserRoleResponse(result));
        responseObserver.onCompleted();
    }

    @Override
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('admin:update_user')")
    public void updateUserStatus(UpdateUserStatusRequest request, StreamObserver<UpdateUserStatusResponse> responseObserver) {
        UpdateUserStatusCommand command = mapper.toUpdateUserStatusCommand(request);
        UpdateUserStatusResult result = updateUserStatusUseCase.execute(command);
        responseObserver.onNext(mapper.toUpdateUserStatusResponse(result));
        responseObserver.onCompleted();
    }

    @Override
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('admin:manage_roles')")
    public void listRoles(ListRolesRequest request, StreamObserver<ListRolesResponse> responseObserver) {
        ListRolesCommand command = mapper.toListRolesCommand(request);
        ListRolesResult result = listRolesUseCase.execute(command);
        responseObserver.onNext(mapper.toListRolesResponse(result, request.getPage(), request.getSize()));
        responseObserver.onCompleted();
    }

    @Override
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('admin:manage_roles')")
    public void listPermissions(ListPermissionsRequest request, StreamObserver<ListPermissionsResponse> responseObserver) {
        ListPermissionsCommand command = mapper.toListPermissionsCommand(request);
        ListPermissionsResult result = listPermissionsUseCase.execute(command);
        responseObserver.onNext(mapper.toListPermissionsResponse(result, request.getPage(), request.getSize()));
        responseObserver.onCompleted();
    }
}
