package com.nmin.Identity_service.application.auth.gateway;

import java.util.Optional;

/** Resolves configured internal service clients and their hashed secrets. */
public interface ServiceClientGateway {

    /** Returns the BCrypt-hashed secret for {@code clientId}, or empty if unknown or disabled. */
    Optional<String> findSecretHashByClientId(String clientId);
}
