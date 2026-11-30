package com.nmin.Identity_service.infrastructure.ratelimit;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * In-memory token buckets, one per key. Single instance only (PRODUCT NFR10). The map is size-bounded and
 * evicts the least recently used key, so a flood of distinct keys cannot grow memory; an evicted key simply
 * starts again with a full bucket.
 */
public class BucketRegistry {

    private final Map<String, Bucket> buckets;

    public BucketRegistry(int maxKeys) {
        this.buckets = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Bucket> eldest) {
                return size() > maxKeys;
            }
        };
    }

    /** Takes one token from the key's bucket (created with {@code capacity} per {@code period} on first use). */
    public boolean tryConsume(String key, long capacity, Duration period) {
        Bucket bucket;
        synchronized (buckets) {
            bucket = buckets.computeIfAbsent(key, k -> Bucket.builder()
                    .addLimit(Bandwidth.builder().capacity(capacity).refillGreedy(capacity, period).build())
                    .build());
        }
        return bucket.tryConsume(1);
    }
}
