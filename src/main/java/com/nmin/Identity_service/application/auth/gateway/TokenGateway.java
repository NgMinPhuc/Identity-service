package com.nmin.Identity_service.application.auth.gateway;

import com.nmin.Identity_service.domain.auth.Auth;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface TokenGateway {

    /** Access tokens are short-lived; other services verify them locally with the JWKS. */
    long ACCESS_TOKEN_TTL_SECONDS = 900L;
    /** Service-to-service tokens carry role SERVICE and expire after 5 minutes (ADR-0005). */
    long SERVICE_TOKEN_TTL_SECONDS = 300L;

    String generateAccessToken(Auth auth, UUID userId, String username, List<String> roles, List<String> permissions, long tokenVersion);
    String generateServiceToken(String clientId);
    Map<String, Object> validateAndExtractClaims(String token);
    Map<String, Object> parseClaimsIgnoreExpiry(String token);

    /** Public JWK set (RFC 7517) that verifies tokens signed by {@link #generateAccessToken}. */
    String publicJwksJson();
}
