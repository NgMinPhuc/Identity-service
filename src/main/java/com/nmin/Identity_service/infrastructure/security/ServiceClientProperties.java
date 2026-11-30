package com.nmin.Identity_service.infrastructure.security;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

@Getter
@Setter
@ConfigurationProperties(prefix = "service-auth")
public class ServiceClientProperties {

    /** Map of internal client_id -> BCrypt-hashed client_secret. Blank values disable that client. */
    private Map<String, String> clients = new HashMap<>();
}
