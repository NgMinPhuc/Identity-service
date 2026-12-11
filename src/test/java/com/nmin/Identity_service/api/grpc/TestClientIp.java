package com.nmin.Identity_service.api.grpc;

import io.grpc.ClientInterceptor;
import io.grpc.Metadata;
import io.grpc.stub.MetadataUtils;

import java.util.UUID;

/**
 * Rate limiting is per client IP and all in-process test calls would share "unknown-ip", so the buckets
 * (which live as long as the cached Spring context) would run dry across test classes. Each caller of
 * this helper gets its own forwarded IP.
 */
public final class TestClientIp {

    private static final Metadata.Key<String> X_FORWARDED_FOR =
            Metadata.Key.of("X-Forwarded-For", Metadata.ASCII_STRING_MARSHALLER);

    private TestClientIp() {}

    public static ClientInterceptor unique() {
        Metadata headers = new Metadata();
        headers.put(X_FORWARDED_FOR, "test-" + UUID.randomUUID());
        return MetadataUtils.newAttachHeadersInterceptor(headers);
    }

    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("Authorization", Metadata.ASCII_STRING_MARSHALLER);

    /** Sends {@code Authorization: Bearer <token>} on every call of the stub. */
    public static ClientInterceptor bearer(String accessToken) {
        Metadata headers = new Metadata();
        headers.put(AUTHORIZATION, "Bearer " + accessToken);
        return MetadataUtils.newAttachHeadersInterceptor(headers);
    }
}
