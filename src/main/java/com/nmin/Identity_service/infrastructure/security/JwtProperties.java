package com.nmin.Identity_service.infrastructure.security;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    /** PKCS#8 PEM file holding the RSA signing key (env JWT_PRIVATE_KEY_PATH). Required in the prod profile. */
    private String privateKeyPath;

    /** {@code kid} published in the JWKS and set in every token header (env JWT_KEY_ID). */
    private String keyId;
}
