package com.nmin.Identity_service.application.user.usecase;

import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.application.user.command.UpdateUserRoleCommand;
import com.nmin.Identity_service.application.user.result.UpdateUserRoleResult;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.role.Role;
import com.nmin.Identity_service.domain.role.repository.RoleRepository;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.RoleNotFoundException;
import com.nmin.Identity_service.domain.user.exception.UserDomainException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UpdateUserRoleUseCase {

    UserRepository userRepository;
    AuthRepository authRepository;
    RoleRepository roleRepository;
    TokenVersionGateway tokenVersionGateway;
    RefreshTokenGateway refreshTokenGateway;

    public UpdateUserRoleResult execute(UpdateUserRoleCommand command) {
        log.info("Updating role for userId: {}", command.userId());
        validateInput(command);

        // An admin demoting (or otherwise editing) themselves could leave the system without an admin.
        if (command.userId().equals(command.caller().userId())) {
            log.warn("Rejected self role change by userId: {}", command.userId());
            throw new UserDomainException(UserErrorCode.CANNOT_CHANGE_OWN_ROLE);
        }

        User user = userRepository.findById(command.userId())
                .orElseThrow(UserNotFoundException::new);
        Role role = roleRepository.findById(command.roleId())
                .orElseThrow(RoleNotFoundException::new);

        if (user.isActive()
                && !"ADMIN".equals(role.name())
                && authRepository.findRoleNamesByAuthId(user.getAuthId()).contains("ADMIN")
                && userRepository.countActiveAdminsForUpdate() <= 1) {
            log.warn("Rejected demoting last active admin userId: {}", command.userId());
            throw new UserDomainException(UserErrorCode.LAST_ACTIVE_ADMIN);
        }

        // 1. Update user profile role
        user.updateRole(role.name());
        User saved = userRepository.save(user);

        // 2. Sync auth_role for JWT claims
        authRepository.updateAuthRole(user.getAuthId(), role.roleId());

        // 3. Invalidate existing tokens
        tokenVersionGateway.increment(user.getUserId());
        refreshTokenGateway.revokeAll(user.getUserId());

        log.info("Role updated successfully for userId: {}", saved.getUserId());
        return new UpdateUserRoleResult(saved.getUserId(), saved.getRole(), saved.getUpdatedAt());
    }

    private void validateInput(UpdateUserRoleCommand command) {
        if (command.caller() == null || command.caller().userId() == null) {
            throw new InvalidTokenException("Authentication is required");
        }
        if (command.userId() == null) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "user_id is required");
        }
        if (command.roleId() == null) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "role_id is required");
        }
    }
}
