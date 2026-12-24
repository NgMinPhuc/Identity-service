package com.nmin.Identity_service.application.user.usecase;

import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.application.user.command.UpdateUserStatusCommand;
import com.nmin.Identity_service.application.user.result.UpdateUserStatusResult;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.User;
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

import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UpdateUserStatusUseCase {

    private static final Set<String> VALID_STATUSES = Set.of("ACTIVE", "INACTIVE", "BANNED");

    UserRepository userRepository;
    AuthRepository authRepository;
    TokenVersionGateway tokenVersionGateway;
    RefreshTokenGateway refreshTokenGateway;

    @Transactional
    public UpdateUserStatusResult execute(UpdateUserStatusCommand command) {
        validateInput(command);

        if (isRestricted(command.status())
                && command.caller() != null
                && command.userId().equals(command.caller().userId())) {
            log.warn("Rejected self status restriction by userId: {}", command.userId());
            throw new UserDomainException(UserErrorCode.CANNOT_DISABLE_OWN_ACCOUNT);
        }

        User user = userRepository.findById(command.userId())
                .orElseThrow(UserNotFoundException::new);

        if (isRestricted(command.status())
                && user.isActive()
                && authRepository.findRoleNamesByAuthId(user.getAuthId()).contains("ADMIN")
                && userRepository.countActiveAdminsForUpdate() <= 1) {
            log.warn("Rejected restricting last active admin userId: {}", command.userId());
            throw new UserDomainException(UserErrorCode.LAST_ACTIVE_ADMIN);
        }

        String previousStatus = user.getStatus();
        user.setStatus(command.status());
        User saved = userRepository.save(user);

        // Immediately invalidate all active sessions when user is suspended or banned.
        // Incrementing token_ver forces every in-flight JWT to be rejected on next
        // validation (the tv claim will no longer match the stored version).
        if (!previousStatus.equals(command.status())
                && (isRestricted(command.status()))) {
            tokenVersionGateway.increment(user.getUserId());
            refreshTokenGateway.revokeAll(user.getUserId());
            log.info("Revoked all tokens for userId {} after status change to {}",
                    command.userId(), command.status());
        }

        log.info("UpdateUserStatus: userId={} status changed {} → {}",
                command.userId(), previousStatus, command.status());
        return new UpdateUserStatusResult(saved.getUserId(), saved.getStatus());
    }

    private void validateInput(UpdateUserStatusCommand command) {
        if (command.userId() == null) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "user_id is required");
        }
        if (command.status() == null || !VALID_STATUSES.contains(command.status())) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED,
                    "status must be one of: ACTIVE, INACTIVE, BANNED");
        }
    }

    private boolean isRestricted(String status) {
        return "INACTIVE".equals(status) || "BANNED".equals(status);
    }
}
