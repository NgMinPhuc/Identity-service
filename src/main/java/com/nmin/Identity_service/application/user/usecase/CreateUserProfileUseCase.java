package com.nmin.Identity_service.application.user.usecase;

import com.nmin.Identity_service.domain.user.User;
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
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CreateUserProfileUseCase {

    UserRepository userRepository;

    @Transactional
    public User execute(UUID authId, String email, String username, String fullName) {
        User user = new User();
        user.setAuthId(authId);
        user.setEmail(email);
        user.setUsername(username);
        user.setFullName(fullName);
        user.setStatus("ACTIVE");

        User saved = userRepository.save(user);
        log.info("Created user profile: {}", saved.getUserId());
        return saved;
    }
}