package com.nmin.Identity_service.application.user.gateway;

import java.util.UUID;

/**
 * Fan-out purge contract to Interview and CV services when a user deletes their account (ADR-0002).
 * Implementations must be safe to retry: downstream {@code PurgeUser} RPCs are idempotent.
 */
public interface UserPurgeGateway {

    /**
     * Purges the user's data in Interview and CV services.
     *
     * @throws com.nmin.Identity_service.domain.exception.IdentityException with
     *         {@code UserErrorCode.DOWNSTREAM_UNAVAILABLE} if either downstream call fails
     */
    void purgeInterviewAndCv(UUID userId);
}
