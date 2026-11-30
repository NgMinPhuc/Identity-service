package com.nmin.Identity_service.infrastructure.persistence.repository;

import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Repository
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class JpaTokenVersionGateway implements TokenVersionGateway {

    UserJpaRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public long current(UUID userId) {
        return userRepository.findTokenVersion(userId).orElseThrow(UserNotFoundException::new);
    }

    // single atomic UPDATE ... SET token_version = token_version + 1, so concurrent bumps never lose an increment
    @Override
    @Transactional
    public long increment(UUID userId) {
        if (userRepository.incrementTokenVersion(userId) == 0) {
            throw new UserNotFoundException();
        }
        return current(userId);
    }
}
