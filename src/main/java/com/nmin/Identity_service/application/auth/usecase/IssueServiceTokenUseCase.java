package com.nmin.Identity_service.application.auth.usecase;

import com.nmin.Identity_service.application.auth.command.IssueServiceTokenCommand;
import com.nmin.Identity_service.application.auth.gateway.PasswordGateway;
import com.nmin.Identity_service.application.auth.gateway.ServiceClientGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenGateway;
import com.nmin.Identity_service.application.auth.result.IssueServiceTokenResult;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.exception.IdentityException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Issues short-lived (5-minute) RS256 JWTs with role {@code SERVICE} for internal
 * service-to-service background jobs and long-running streams (ADR-0005).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class IssueServiceTokenUseCase {

    // Valid BCrypt hash used to keep response timing uniform when clientId is unknown.
    private static final String DUMMY_BCRYPT_HASH =
            "$2a$12$R9h/cIPz0gi.URNNX3kh2OPST9/PgBkqquzi.Ss7KIUgO2t0jWMUW";

    ServiceClientGateway serviceClientGateway;
    PasswordGateway passwordGateway;
    TokenGateway tokenGateway;

    public IssueServiceTokenResult execute(IssueServiceTokenCommand command) {
        if (command == null
                || command.clientId() == null || command.clientId().isBlank()
                || command.clientSecret() == null || command.clientSecret().isBlank()) {
            throw new IdentityException(AuthErrorCode.INVALID_CREDENTIALS, "Invalid client credentials");
        }

        String clientId = command.clientId().trim();
        String secretHash = serviceClientGateway.findSecretHashByClientId(clientId).orElse(null);

        boolean matched = secretHash != null
                ? passwordGateway.matches(command.clientSecret(), secretHash)
                : passwordGateway.matches(command.clientSecret(), DUMMY_BCRYPT_HASH) && false;

        if (!matched) {
            log.warn("Rejected service token request for clientId: {}", clientId);
            throw new IdentityException(AuthErrorCode.INVALID_CREDENTIALS, "Invalid client credentials");
        }

        String token = tokenGateway.generateServiceToken(clientId);
        log.info("Issued SERVICE token for clientId: {}", clientId);
        return new IssueServiceTokenResult(token, TokenGateway.SERVICE_TOKEN_TTL_SECONDS, "Bearer");
    }
}
