package com.nmin.Identity_service.application.user.usecase;

import com.nmin.Identity_service.application.user.command.GetUserCommand;
import com.nmin.Identity_service.application.user.result.GetUserResult;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.exception.AuthNotFoundException;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.permission.repository.PermissionRepository;
import com.nmin.Identity_service.domain.role.repository.RoleRepository;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class GetUserUseCase {

    UserRepository userRepository;
    AuthRepository authRepository;
    RoleRepository roleRepository;
    PermissionRepository permissionRepository;

    @Transactional(readOnly = true)
    public GetUserResult execute(GetUserCommand command) {
        User user = userRepository.findById(command.userId())
                .orElseThrow(UserNotFoundException::new);

        Auth auth = authRepository.findById(user.getAuthId())
                .orElseThrow(AuthNotFoundException::new);

        // Retrieve role names the user has, then look up full metadata
        List<String> roleNames = authRepository.findRoleNamesByAuthId(user.getAuthId());
        List<GetUserResult.RoleDetail> roleDetails = resolveRoleDetails(roleNames);

        // Retrieve permission names the user has, then look up full metadata
        List<String> permNames = authRepository.findPermissionNamesByAuthId(user.getAuthId());
        List<GetUserResult.PermissionDetail> permDetails = resolvePermissionDetails(permNames);

        log.info("GetUser successful for userId: {}", command.userId());
        return new GetUserResult(
                user.getUserId(),
                user.getEmail(),
                user.getUsername(),
                user.getFullName(),
                user.getAvatarUrl(),
                user.getBio(),
                user.getStatus(),
                roleDetails,
                permDetails,
                auth.getProvider(),
                auth.isEmailVerified(),
                auth.getLastLoginAt(),
                user.getCreatedAt()
        );
    }

    /** Resolves role metadata for the names the user holds in one query (no N+1). */
    private List<GetUserResult.RoleDetail> resolveRoleDetails(List<String> roleNames) {
        return roleRepository.findByNames(roleNames).stream()
                .map(r -> new GetUserResult.RoleDetail(
                        r.roleId().toString(),
                        r.name(),
                        r.isSystem()
                ))
                .toList();
    }

    /** Resolves permission metadata for the names the user holds in one query. */
    private List<GetUserResult.PermissionDetail> resolvePermissionDetails(List<String> permNames) {
        return permissionRepository.findByNames(permNames).stream()
                .map(p -> new GetUserResult.PermissionDetail(
                        p.permissionId().toString(),
                        p.name(),
                        p.resource(),
                        p.action()
                ))
                .toList();
    }
}
