package com.nmin.Identity_service.infrastructure.ratelimit;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class BucketRegistryTest {

    private static final Duration PERIOD = Duration.ofHours(1);

    @Test
    void allowsUpToCapacityThenRejects() {
        BucketRegistry registry = new BucketRegistry(100);

        for (int i = 0; i < 3; i++) {
            assertThat(registry.tryConsume("k", 3, PERIOD)).isTrue();
        }
        assertThat(registry.tryConsume("k", 3, PERIOD)).isFalse();
    }

    @Test
    void keysAreIndependent() {
        BucketRegistry registry = new BucketRegistry(100);

        assertThat(registry.tryConsume("a", 1, PERIOD)).isTrue();
        assertThat(registry.tryConsume("a", 1, PERIOD)).isFalse();
        assertThat(registry.tryConsume("b", 1, PERIOD)).isTrue();
    }

    @Test
    void evictsLeastRecentlyUsedKeyWhenFull_soMemoryStaysBounded() {
        BucketRegistry registry = new BucketRegistry(2);
        assertThat(registry.tryConsume("a", 1, PERIOD)).isTrue();
        assertThat(registry.tryConsume("b", 1, PERIOD)).isTrue();
        assertThat(registry.tryConsume("c", 1, PERIOD)).isTrue(); // evicts "a"

        // "a" was evicted, so it starts over with a full bucket; "c" is still tracked and exhausted
        assertThat(registry.tryConsume("a", 1, PERIOD)).isTrue();
        assertThat(registry.tryConsume("c", 1, PERIOD)).isFalse();
    }
}
