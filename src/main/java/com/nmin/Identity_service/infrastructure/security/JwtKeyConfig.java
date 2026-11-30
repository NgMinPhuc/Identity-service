package com.nmin.Identity_service.infrastructure.security;

import com.nimbusds.jose.jwk.RSAKey;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

@Configuration
public class JwtKeyConfig {

    @Bean
    public RSAKey jwtSigningKey(JwtProperties properties, Environment environment) {
        return JwtKeyLoader.load(properties, environment.acceptsProfiles(Profiles.of("prod")));
    }
}
