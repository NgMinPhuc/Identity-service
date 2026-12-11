package com.nmin.Identity_service.application.user.usecase;

import com.nmin.Identity_service.application.user.command.GetProfileCommand;
import com.nmin.Identity_service.application.user.policy.ProfileAccessPolicy;
import com.nmin.Identity_service.application.user.result.GetProfileResult;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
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
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class GetProfileUseCase {

    UserRepository userRepository;
    AuthRepository authRepository;

    @Transactional(readOnly = true)
    public GetProfileResult execute(GetProfileCommand command) {
        UUID targetUserId = ProfileAccessPolicy.resolveTarget(command.caller(), command.userId());
        User user = userRepository.findById(targetUserId)
                .orElseThrow(UserNotFoundException::new);

        if (user.isDeleted()) {
            log.warn("GetProfile blocked — userId {} is soft-deleted", targetUserId);
            throw new UserNotFoundException();
        }

        List<String> roles       = authRepository.findRoleNamesByAuthId(user.getAuthId());
        List<String> permissions = authRepository.findPermissionNamesByAuthId(user.getAuthId());

        log.info("GetProfile successful for userId: {}", user.getUserId());
        return new GetProfileResult(
                user.getUserId(),
                user.getEmail(),
                user.getUsername(),
                user.getFullName(),
                user.getAvatarUrl(),
                user.getBio(),
                user.getStatus(),
                roles,
                permissions,
                user.getCreatedAt()
        );
    }
}
