package com.nmin.Identity_service.infrastructure.config;

import com.nmin.Identity_service.infrastructure.ratelimit.BucketRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RateLimitConfig {

    private static final int MAX_TRACKED_KEYS = 10_000;

    @Bean
    public BucketRegistry bucketRegistry() {
        return new BucketRegistry(MAX_TRACKED_KEYS);
    }
}
