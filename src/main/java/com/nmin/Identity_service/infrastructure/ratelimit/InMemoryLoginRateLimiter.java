package com.nmin.Identity_service.infrastructure.ratelimit;

import com.nmin.Identity_service.application.auth.gateway.LoginRateLimiter;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class InMemoryLoginRateLimiter implements LoginRateLimiter {

    private static final long MAX_ATTEMPTS = 10;
    private static final Duration WINDOW = Duration.ofMinutes(1);

    BucketRegistry bucketRegistry;

    @Override
    public boolean tryAcquire(String key) {
        return bucketRegistry.tryConsume(key, MAX_ATTEMPTS, WINDOW);
    }
}
