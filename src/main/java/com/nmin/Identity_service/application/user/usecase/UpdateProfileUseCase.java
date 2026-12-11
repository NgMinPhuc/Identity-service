package com.nmin.Identity_service.application.user.usecase;

import com.nmin.Identity_service.application.user.command.UpdateProfileCommand;
import com.nmin.Identity_service.application.user.policy.ProfileAccessPolicy;
import com.nmin.Identity_service.application.user.result.UpdateProfileResult;
import com.nmin.Identity_service.domain.auth.exception.AccountSuspendedException;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.domain.user.exception.UsernameAlreadyExistsException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UpdateProfileUseCase {

    UserRepository userRepository;

    public UpdateProfileResult execute(UpdateProfileCommand command) {
        UUID targetUserId = ProfileAccessPolicy.resolveTarget(command.caller(), command.userId());
        log.info("Updating profile for userId: {}", targetUserId);
        validateInput(command);
        User updatedUser = extractAndUpdateUser(targetUserId, command);
        log.info("Profile updated successfully for userId: {}", updatedUser.getUserId());
        return buildResult(updatedUser);
    }

    private void validateInput(UpdateProfileCommand command) {
        if (command.username() != null) {
            if (command.username().isBlank()) {
                throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "username must not be blank");
            }
            if (!command.username().matches("[a-zA-Z0-9_]{3,50}")) {
                throw new IdentityException(UserErrorCode.VALIDATION_FAILED,
                        "username must be 3-50 characters and contain only letters, digits, or underscores");
            }
        }
        if (command.fullName() != null && command.fullName().isBlank()) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "full_name must not be blank");
        }
        if (command.fullName() != null && command.fullName().length() > 255) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "full_name must not exceed 255 characters");
        }
        if (command.avatarUrl() != null && command.avatarUrl().isBlank()) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "avatar_url must not be blank");
        }
        if (command.avatarUrl() != null && command.avatarUrl().length() > 500) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "avatar_url must not exceed 500 characters");
        }
        if (command.bio() != null && command.bio().length() > 1000) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "bio must not exceed 1000 characters");
        }
    }

    private User extractAndUpdateUser(UUID targetUserId, UpdateProfileCommand command) {
        User user = userRepository.findById(targetUserId)
                .filter(u -> !u.isDeleted())
                .orElseThrow(UserNotFoundException::new);

        if (user.isSuspended()) {
            log.warn("UpdateProfile blocked — userId {} is suspended (status: {})", targetUserId, user.getStatus());
            throw new AccountSuspendedException();
        }

        if (!hasAnyUpdate(command)) {
            log.info("No fields to update for userId: {}", targetUserId);
            return user;
        }

        if (command.username() != null) {
            userRepository.findByUsername(command.username())
                    .filter(existing -> !existing.getUserId().equals(user.getUserId()))
                    .ifPresent(ignored -> {
                        throw new UsernameAlreadyExistsException("Username already taken: " + command.username());
                    });
        }

        user.applyProfileUpdate(command.username(), command.fullName(), command.bio(), command.avatarUrl());
        return userRepository.save(user);
    }

    private boolean hasAnyUpdate(UpdateProfileCommand command) {
        return command.username()  != null
            || command.fullName()  != null
            || command.bio()       != null
            || command.avatarUrl() != null;
    }

    private UpdateProfileResult buildResult(User user) {
        return new UpdateProfileResult(
                user.getUserId(),
                user.getEmail(),
                user.getUsername(),
                user.getFullName(),
                user.getAvatarUrl(),
                user.getBio(),
                user.getUpdatedAt()
        );
    }
}
