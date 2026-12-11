package com.nmin.Identity_service.application.auth.gateway;

import java.util.UUID;

/** The per-user {@code token_ver}: bumping it makes every access token issued before the bump invalid. */
public interface TokenVersionGateway {

    long current(UUID userId);

    long increment(UUID userId);
}
