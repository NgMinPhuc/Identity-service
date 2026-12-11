package com.nmin.Identity_service.infrastructure.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nmin.Identity_service.application.auth.gateway.TokenGateway;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.auth.exception.TokenExpiredException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.text.ParseException;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Signs access tokens with RS256; every other service verifies them with the public JWKS. */
@Slf4j
@Service
public class JwtService implements TokenGateway {

    static final String ISSUER = "identity-service";
    static final String AUDIENCE = "interview-platform";

    private final RSAKey signingKey;
    private final RSASSASigner signer;
    private final RSASSAVerifier verifier;
    private final String jwksJson;

    public JwtService(RSAKey signingKey) {
        try {
            this.signingKey = signingKey;
            this.signer = new RSASSASigner(signingKey);
            this.verifier = new RSASSAVerifier(signingKey.toRSAPublicKey());
            this.jwksJson = new JWKSet(signingKey.toPublicJWK()).toString();
        } catch (JOSEException e) {
            throw new IllegalStateException("Invalid JWT signing key", e);
        }
    }

    @Override
    public String generateAccessToken(Auth auth, UUID userId, String username, List<String> roles, List<String> permissions, long tokenVersion) {
        Date now = new Date();
        Date exp = new Date(now.getTime() + ACCESS_TOKEN_TTL_SECONDS * 1000L);

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .jwtID(UUID.randomUUID().toString())
                .subject(auth.getAuthId().toString())
                .claim("userId", userId.toString())
                .claim("email", auth.getEmail())
                .claim("username", username)
                .claim("roles", roles)
                .claim("permissions", permissions)
                .claim("tv", tokenVersion)
                .issueTime(now)
                .expirationTime(exp)
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .build();

        return sign(claims);
    }

    @Override
    public String generateServiceToken(String clientId) {
        Date now = new Date();
        Date exp = new Date(now.getTime() + SERVICE_TOKEN_TTL_SECONDS * 1000L);

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .jwtID(UUID.randomUUID().toString())
                .subject(clientId)
                .claim("type", "service")
                .claim("roles", List.of("SERVICE"))
                .claim("permissions", List.of())
                .issueTime(now)
                .expirationTime(exp)
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .build();

        return sign(claims);
    }

    @Override
    public Map<String, Object> validateAndExtractClaims(String token) {
        JWTClaimsSet claims = verifiedClaims(token);
        // throw TokenExpiredException so clients can distinguish expired vs invalid
        Date exp = claims.getExpirationTime();
        if (exp == null || exp.before(new Date())) {
            throw new TokenExpiredException();
        }
        return claims.toJSONObject();
    }

    @Override
    public Map<String, Object> parseClaimsIgnoreExpiry(String token) {
        return verifiedClaims(token).toJSONObject();
    }

    @Override
    public String publicJwksJson() {
        return jwksJson;
    }

    /** Signature (RS256 + our key id), issuer and audience are checked here; expiry is the caller's call. */
    private JWTClaimsSet verifiedClaims(String token) {
        try {
            SignedJWT jwt = SignedJWT.parse(token);

            if (!JWSAlgorithm.RS256.equals(jwt.getHeader().getAlgorithm())) {
                throw new InvalidTokenException("Unsupported token algorithm");
            }
            String kid = jwt.getHeader().getKeyID();
            if (kid != null && !kid.equals(signingKey.getKeyID())) {
                throw new InvalidTokenException("Unknown signing key");
            }
            if (!jwt.verify(verifier)) {
                throw new InvalidTokenException("Token signature verification failed");
            }

            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            if (!ISSUER.equals(claims.getIssuer())) {
                throw new InvalidTokenException("Invalid token issuer");
            }
            if (claims.getAudience() == null || !claims.getAudience().contains(AUDIENCE)) {
                throw new InvalidTokenException("Invalid token audience");
            }
            return claims;
        } catch (ParseException | JOSEException e) {
            throw new InvalidTokenException("Cannot parse or verify token");
        }
    }

    private String sign(JWTClaimsSet claims) {
        try {
            JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID()).build();
            SignedJWT jwt = new SignedJWT(header, claims);
            jwt.sign(signer);
            return jwt.serialize();
        } catch (JOSEException e) {
            log.error("Failed to sign JWT", e);
            throw new IllegalStateException("JWT signing failed", e);
        }
    }
}
