package com.nmin.Identity_service.application.user.usecase;

import com.nmin.Identity_service.application.user.result.GetProfileResult;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Internal lookup for trusted services (no ownership check; the RPC is restricted to ROLE_GATEWAY). */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class GetUserInfoUseCase {

    UserRepository userRepository;
    AuthRepository authRepository;

    @Transactional(readOnly = true)
    public GetProfileResult execute(UUID userId) {
        User user = userRepository.findById(userId)
                .filter(u -> !u.isDeleted())
                .orElseThrow(UserNotFoundException::new);

        List<String> roles = authRepository.findRoleNamesByAuthId(user.getAuthId());
        List<String> permissions = authRepository.findPermissionNamesByAuthId(user.getAuthId());
        return new GetProfileResult(
                user.getUserId(), user.getEmail(), user.getUsername(), user.getFullName(),
                user.getAvatarUrl(), user.getBio(), user.getStatus(), roles, permissions, user.getCreatedAt());
    }
}
