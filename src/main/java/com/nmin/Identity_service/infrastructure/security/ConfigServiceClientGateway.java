package com.nmin.Identity_service.infrastructure.security;

import com.nmin.Identity_service.application.auth.gateway.ServiceClientGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
@EnableConfigurationProperties(ServiceClientProperties.class)
public class ConfigServiceClientGateway implements ServiceClientGateway {

    private final ServiceClientProperties properties;

    @Override
    public Optional<String> findSecretHashByClientId(String clientId) {
        if (clientId == null || clientId.isBlank() || properties.getClients() == null) {
            return Optional.empty();
        }
        String hash = properties.getClients().get(clientId);
        if (hash == null || hash.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(hash.trim());
    }
}
