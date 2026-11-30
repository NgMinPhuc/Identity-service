package com.nmin.Identity_service.application.auth;

import com.nmin.Identity_service.application.auth.command.IssueServiceTokenCommand;
import com.nmin.Identity_service.application.auth.gateway.PasswordGateway;
import com.nmin.Identity_service.application.auth.gateway.ServiceClientGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenGateway;
import com.nmin.Identity_service.application.auth.result.IssueServiceTokenResult;
import com.nmin.Identity_service.application.auth.usecase.IssueServiceTokenUseCase;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.exception.IdentityException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IssueServiceTokenUseCaseTest {

    @Mock
    ServiceClientGateway serviceClientGateway;

    @Mock
    PasswordGateway passwordGateway;

    @Mock
    TokenGateway tokenGateway;

    @InjectMocks
    IssueServiceTokenUseCase useCase;

    @Test
    void execute_withValidClientCredentials_returnsFiveMinuteBearerToken() {
        when(serviceClientGateway.findSecretHashByClientId("interview-service"))
                .thenReturn(Optional.of("$2a$12$hashed"));
        when(passwordGateway.matches("raw-secret", "$2a$12$hashed")).thenReturn(true);
        when(tokenGateway.generateServiceToken("interview-service")).thenReturn("jwt-service-token");

        IssueServiceTokenResult result = useCase.execute(
                new IssueServiceTokenCommand("interview-service", "raw-secret"));

        assertThat(result.accessToken()).isEqualTo("jwt-service-token");
        assertThat(result.expiresIn()).isEqualTo(300L);
        assertThat(result.tokenType()).isEqualTo("Bearer");
    }

    @Test
    void execute_withUnknownClient_runsDummyMatchAndThrowsInvalidCredentials() {
        when(serviceClientGateway.findSecretHashByClientId("unknown")).thenReturn(Optional.empty());
        when(passwordGateway.matches(eq("raw-secret"), anyString())).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(new IssueServiceTokenCommand("unknown", "raw-secret")))
                .isInstanceOf(IdentityException.class)
                .extracting(e -> ((IdentityException) e).getErrorCode())
                .isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);

        verify(passwordGateway).matches(eq("raw-secret"), anyString());
        verify(tokenGateway, never()).generateServiceToken(anyString());
    }

    @Test
    void execute_withWrongSecret_throwsInvalidCredentials() {
        when(serviceClientGateway.findSecretHashByClientId("cv-service"))
                .thenReturn(Optional.of("$2a$12$hashed"));
        when(passwordGateway.matches("wrong", "$2a$12$hashed")).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(new IssueServiceTokenCommand("cv-service", "wrong")))
                .isInstanceOf(IdentityException.class)
                .extracting(e -> ((IdentityException) e).getErrorCode())
                .isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);

        verify(tokenGateway, never()).generateServiceToken(anyString());
    }

    @Test
    void execute_withBlankFields_throwsInvalidCredentials() {
        assertThatThrownBy(() -> useCase.execute(new IssueServiceTokenCommand(" ", "secret")))
                .isInstanceOf(IdentityException.class)
                .extracting(e -> ((IdentityException) e).getErrorCode())
                .isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);

        assertThatThrownBy(() -> useCase.execute(new IssueServiceTokenCommand("cv-service", "")))
                .isInstanceOf(IdentityException.class)
                .extracting(e -> ((IdentityException) e).getErrorCode())
                .isEqualTo(AuthErrorCode.INVALID_CREDENTIALS);
    }
}
