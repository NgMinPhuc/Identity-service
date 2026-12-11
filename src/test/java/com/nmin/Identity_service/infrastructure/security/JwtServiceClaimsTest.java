package com.nmin.Identity_service.infrastructure.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nmin.Identity_service.application.auth.gateway.TokenGateway;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.auth.exception.TokenExpiredException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.text.ParseException;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pins the claim shapes that ValidateTokenUseCase relies on, and the RS256 + JWKS contract other services rely on. */
class JwtServiceClaimsTest {

    private static final String KID = "test-key-1";

    private RSAKey key;
    private JwtService jwtService;
    private Auth auth;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        key = JwtTestKeys.rsaKey(KID);
        jwtService = new JwtService(key);
        auth = Auth.create("user@example.com", "hash", "LOCAL", List.of());
        auth.setAuthId(UUID.randomUUID());
    }

    private String accessToken() {
        return jwtService.generateAccessToken(auth, userId, "user123", List.of("USER"), List.of("user:read_profile"), 7L);
    }

    @Test
    void accessTokenClaims_exposeNumericExpAndVersionAndLists() {
        Map<String, Object> claims = jwtService.validateAndExtractClaims(accessToken());

        assertThat(claims.get("exp")).isInstanceOf(Number.class);
        assertThat(((Number) claims.get("exp")).longValue() * 1000).isGreaterThan(System.currentTimeMillis());
        assertThat(((Number) claims.get("tv")).longValue()).isEqualTo(7L);
        assertThat(claims.get("userId")).isEqualTo(userId.toString());
        assertThat(claims.get("roles")).isEqualTo(List.of("USER"));
        assertThat(claims.get("iss")).isEqualTo("identity-service");
        assertThat(claims.get("aud")).isEqualTo("interview-platform");
        assertThat(claims.get("type")).isNull();
    }

    @Test
    void accessToken_lastsFifteenMinutes() {
        Map<String, Object> claims = jwtService.validateAndExtractClaims(accessToken());

        long lifetimeSeconds = ((Number) claims.get("exp")).longValue() - ((Number) claims.get("iat")).longValue();
        assertThat(lifetimeSeconds).isEqualTo(900L).isEqualTo(TokenGateway.ACCESS_TOKEN_TTL_SECONDS);
    }

    @Test
    void accessToken_isSignedWithRs256AndCarriesTheKid() throws ParseException {
        SignedJWT jwt = SignedJWT.parse(accessToken());

        assertThat(jwt.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.RS256);
        assertThat(jwt.getHeader().getKeyID()).isEqualTo(KID);
    }

    @Test
    void jwks_containsTheSigningKidAndVerifiesTokensWithoutPrivateMaterial() throws Exception {
        JWKSet published = JWKSet.parse(jwtService.publicJwksJson());

        assertThat(published.getKeys()).hasSize(1);
        RSAKey publicKey = published.getKeys().get(0).toRSAKey();
        assertThat(publicKey.getKeyID()).isEqualTo(KID);
        assertThat(publicKey.isPrivate()).isFalse();
        assertThat(jwtService.publicJwksJson()).doesNotContain("\"d\"").doesNotContain("\"p\"").doesNotContain("\"q\"");

        // what a consumer service does: pick the key by kid and verify the signature
        SignedJWT jwt = SignedJWT.parse(accessToken());
        assertThat(published.getKeyByKeyId(jwt.getHeader().getKeyID())).isNotNull();
        assertThat(jwt.verify(new com.nimbusds.jose.crypto.RSASSAVerifier(publicKey))).isTrue();
    }

    @Test
    void tokenSignedByAnotherKey_isRejected() {
        JwtService otherService = new JwtService(JwtTestKeys.rsaKey(KID)); // same kid, different key material
        String forged = otherService.generateAccessToken(auth, userId, "user123", List.of("ADMIN"), List.of(), 7L);

        assertThatThrownBy(() -> jwtService.validateAndExtractClaims(forged))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessage("Token signature verification failed");
    }

    @Test
    void tokenWithUnknownKid_isRejected() {
        JwtService otherService = new JwtService(JwtTestKeys.rsaKey("someone-else"));
        String foreign = otherService.generateAccessToken(auth, userId, "user123", List.of(), List.of(), 0L);

        assertThatThrownBy(() -> jwtService.validateAndExtractClaims(foreign))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessage("Unknown signing key");
    }

    @Test
    void hs256Token_isRejected() throws Exception {
        byte[] secret = "0123456789abcdef0123456789abcdef".getBytes();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims(new Date(System.currentTimeMillis() + 60_000)));
        jwt.sign(new com.nimbusds.jose.crypto.MACSigner(secret));

        assertThatThrownBy(() -> jwtService.validateAndExtractClaims(jwt.serialize()))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessage("Unsupported token algorithm");
    }

    @Test
    void expiredToken_isReportedAsExpiredButStillParsableWhenIgnoringExpiry() throws Exception {
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KID).build(),
                claims(new Date(System.currentTimeMillis() - 1_000)));
        jwt.sign(new RSASSASigner(key));
        String expired = jwt.serialize();

        assertThatThrownBy(() -> jwtService.validateAndExtractClaims(expired)).isInstanceOf(TokenExpiredException.class);
        assertThat(jwtService.parseClaimsIgnoreExpiry(expired).get("userId")).isEqualTo(userId.toString());
    }

    @Test
    void tokenForAnotherAudience_isRejected() throws Exception {
        JWTClaimsSet other = new JWTClaimsSet.Builder(claims(new Date(System.currentTimeMillis() + 60_000)))
                .audience("some-other-service")
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KID).build(), other);
        jwt.sign(new RSASSASigner(key));

        assertThatThrownBy(() -> jwtService.validateAndExtractClaims(jwt.serialize()))
                .isInstanceOf(InvalidTokenException.class)
                .hasMessage("Invalid token audience");
    }

    private JWTClaimsSet claims(Date exp) {
        return new JWTClaimsSet.Builder()
                .jwtID(UUID.randomUUID().toString())
                .subject(auth.getAuthId().toString())
                .claim("userId", userId.toString())
                .issueTime(new Date())
                .expirationTime(exp)
                .issuer("identity-service")
                .audience("interview-platform")
                .build();
    }
}
