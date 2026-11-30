package com.nmin.Identity_service.infrastructure.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.UUID;

/** Builds the RS256 signing key: from a PKCS#8 PEM file, or (outside prod only) an ephemeral key. */
@Slf4j
final class JwtKeyLoader {

    private static final int EPHEMERAL_KEY_BITS = 2048;

    private JwtKeyLoader() {}

    static RSAKey load(JwtProperties properties, boolean prod) {
        String path = properties.getPrivateKeyPath();
        boolean hasPath = path != null && !path.isBlank();
        String keyId = properties.getKeyId();
        boolean hasKeyId = keyId != null && !keyId.isBlank();

        if (!hasPath) {
            if (prod) {
                throw new IllegalStateException(
                        "jwt.private-key-path must be configured in the prod profile (env JWT_PRIVATE_KEY_PATH)");
            }
            log.warn("jwt.private-key-path is not set: using an EPHEMERAL RSA key. Tokens stop verifying on restart; "
                    + "never use this outside local dev/test.");
            return generateEphemeral(hasKeyId ? keyId : UUID.randomUUID().toString());
        }
        if (prod && !hasKeyId) {
            throw new IllegalStateException("jwt.key-id must be configured in the prod profile (env JWT_KEY_ID)");
        }
        return fromPem(Path.of(path), hasKeyId ? keyId : null);
    }

    private static RSAKey fromPem(Path path, String keyId) {
        try {
            String pem = Files.readString(path, StandardCharsets.US_ASCII);
            byte[] der = Base64.getMimeDecoder().decode(pem
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", ""));
            KeyFactory factory = KeyFactory.getInstance("RSA");
            if (!(factory.generatePrivate(new PKCS8EncodedKeySpec(der)) instanceof RSAPrivateCrtKey privateKey)) {
                throw new IllegalStateException("jwt.private-key-path must hold an RSA private key with CRT parameters");
            }
            RSAPublicKey publicKey = (RSAPublicKey) factory.generatePublic(
                    new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
            RSAKey.Builder builder = new RSAKey.Builder(publicKey)
                    .privateKey(privateKey)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256);
            if (keyId != null) {
                builder.keyID(keyId);
            } else {
                builder.keyIDFromThumbprint();
            }
            return builder.build();
        } catch (IOException | GeneralSecurityException | IllegalArgumentException | JOSEException e) {
            // message only: never echo key material
            throw new IllegalStateException("Cannot load the JWT signing key from " + path + ": " + e.getClass().getSimpleName(), e);
        }
    }

    private static RSAKey generateEphemeral(String keyId) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(EPHEMERAL_KEY_BITS);
            var pair = generator.generateKeyPair();
            return new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                    .privateKey(pair.getPrivate())
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .keyID(keyId)
                    .build();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot generate an ephemeral RSA key", e);
        }
    }
}
