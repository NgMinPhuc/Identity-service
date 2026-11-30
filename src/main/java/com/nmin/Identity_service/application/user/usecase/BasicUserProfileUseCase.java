package com.nmin.Identity_service.application.user.usecase;

import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class BasicUserProfileUseCase {

    UserRepository userRepository;

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public User execute(UUID authId) {
        User user = userRepository.findByAuthId(authId)
                .orElseThrow(UserNotFoundException::new);
        log.info("User profile found, userId: {}", user.getUserId());
        return user;
    }
}