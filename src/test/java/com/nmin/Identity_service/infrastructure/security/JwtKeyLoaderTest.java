package com.nmin.Identity_service.infrastructure.security;

import com.nimbusds.jose.jwk.RSAKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtKeyLoaderTest {

    @TempDir
    Path tempDir;

    @Test
    void prodProfileWithoutKeyPath_failsFast() {
        assertThatThrownBy(() -> JwtKeyLoader.load(new JwtProperties(), true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("jwt.private-key-path");
    }

    @Test
    void prodProfileWithBlankKeyPath_failsFast() {
        JwtProperties properties = new JwtProperties();
        properties.setPrivateKeyPath("  ");
        properties.setKeyId("kid-1");

        assertThatThrownBy(() -> JwtKeyLoader.load(properties, true)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void prodProfileWithKeyPathButNoKeyId_failsFast() throws Exception {
        JwtProperties properties = new JwtProperties();
        properties.setPrivateKeyPath(writePem().toString());

        assertThatThrownBy(() -> JwtKeyLoader.load(properties, true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("jwt.key-id");
    }

    @Test
    void nonProdWithoutKeyPath_generatesAnEphemeralKey() {
        RSAKey key = JwtKeyLoader.load(new JwtProperties(), false);

        assertThat(key.isPrivate()).isTrue();
        assertThat(key.getKeyID()).isNotBlank();
        assertThat(key.size()).isGreaterThanOrEqualTo(2048);
    }

    @Test
    void pkcs8PemFile_isLoadedWithTheConfiguredKid() throws Exception {
        JwtProperties properties = new JwtProperties();
        properties.setPrivateKeyPath(writePem().toString());
        properties.setKeyId("prod-key-1");

        RSAKey key = JwtKeyLoader.load(properties, true);

        assertThat(key.getKeyID()).isEqualTo("prod-key-1");
        assertThat(key.isPrivate()).isTrue();
        assertThat(key.toPublicJWK().isPrivate()).isFalse();
    }

    @Test
    void unreadableKeyFile_failsFastWithoutEchoingContent() throws Exception {
        Path bad = tempDir.resolve("bad.pem");
        Files.writeString(bad, "-----BEGIN PRIVATE KEY-----\nbm90LWEta2V5\n-----END PRIVATE KEY-----\n");
        JwtProperties properties = new JwtProperties();
        properties.setPrivateKeyPath(bad.toString());
        properties.setKeyId("k");

        assertThatThrownBy(() -> JwtKeyLoader.load(properties, true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("bm90LWEta2V5");
    }

    private Path writePem() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        String body = Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(pair.getPrivate().getEncoded());
        Path file = tempDir.resolve("key-" + System.nanoTime() + ".pem");
        Files.writeString(file, "-----BEGIN PRIVATE KEY-----\n" + body + "\n-----END PRIVATE KEY-----\n");
        return file;
    }
}
