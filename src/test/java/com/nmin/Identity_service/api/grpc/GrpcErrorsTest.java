package com.nmin.Identity_service.api.grpc;

import com.google.rpc.ErrorInfo;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.auth.exception.EmailAlreadyExistsException;
import com.nmin.Identity_service.domain.auth.exception.InvalidCredentialsException;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class GrpcErrorsTest {

    private final GrpcExceptionHandler handler = new GrpcExceptionHandler();

    private static ErrorInfo errorInfoOf(StatusRuntimeException e) throws Exception {
        com.google.rpc.Status status = StatusProto.fromThrowable(e);
        assertThat(status).isNotNull();
        assertThat(status.getDetailsCount()).isEqualTo(1);
        return status.getDetails(0).unpack(ErrorInfo.class);
    }

    @Test
    void everyDomainErrorCodeHasAnExplicitGrpcStatus() {
        // guards against a new ErrorCode silently falling through to INTERNAL
        Arrays.stream(AuthErrorCode.values())
                .forEach(c -> assertThat(GrpcErrors.codeOf(c)).as(c.name()).isNotEqualTo(Status.Code.INTERNAL));
        Arrays.stream(UserErrorCode.values())
                .forEach(c -> assertThat(GrpcErrors.codeOf(c)).as(c.name()).isNotEqualTo(Status.Code.INTERNAL));
    }

    @Test
    void domainException_mapsToCanonicalStatusWithStableReasonAndDomain() throws Exception {
        StatusRuntimeException e = handler.handleIdentityException(new InvalidCredentialsException());

        assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.UNAUTHENTICATED);
        assertThat(e.getStatus().getDescription()).isEqualTo("Invalid email or password");
        ErrorInfo info = errorInfoOf(e);
        assertThat(info.getReason()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(info.getDomain()).isEqualTo("mydream");
    }

    @Test
    void domainExceptions_mapToDocumentedStatuses() throws Exception {
        assertThat(handler.handleIdentityException(new UserNotFoundException()).getStatus().getCode())
                .isEqualTo(Status.Code.NOT_FOUND);
        assertThat(handler.handleIdentityException(new EmailAlreadyExistsException()).getStatus().getCode())
                .isEqualTo(Status.Code.ALREADY_EXISTS);
        assertThat(handler.handleIdentityException(new IdentityException(UserErrorCode.INVALID_PAGE_SIZE, "size=0"))
                .getStatus().getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT);
        assertThat(handler.handleIdentityException(new IdentityException(AuthErrorCode.ACCOUNT_SUSPENDED))
                .getStatus().getCode()).isEqualTo(Status.Code.PERMISSION_DENIED);
        StatusRuntimeException limited = handler.handleIdentityException(
                new IdentityException(AuthErrorCode.RATE_LIMIT_EXCEEDED));
        assertThat(limited.getStatus().getCode()).isEqualTo(Status.Code.RESOURCE_EXHAUSTED);
        assertThat(errorInfoOf(limited).getReason()).isEqualTo("RATE_LIMIT_EXCEEDED");
    }

    @Test
    void authenticationException_mapsToUnauthenticatedWithoutLeakingDetails() throws Exception {
        StatusRuntimeException e = handler.handleAuthenticationException(new BadCredentialsException("secret detail"));

        assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.UNAUTHENTICATED);
        assertThat(e.getStatus().getDescription()).doesNotContain("secret");
        assertThat(errorInfoOf(e).getReason()).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void accessDenied_mapsToPermissionDenied() throws Exception {
        StatusRuntimeException e = handler.handleAccessDeniedException(new AccessDeniedException("nope"));

        assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.PERMISSION_DENIED);
        assertThat(errorInfoOf(e).getReason()).isEqualTo("PERMISSION_DENIED");
    }

    @Test
    void unexpectedException_mapsToInternalWithGenericMessage() throws Exception {
        StatusRuntimeException e = handler.handleUnexpected(new IllegalStateException("jdbc:postgresql://db/secret"));

        assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.INTERNAL);
        assertThat(e.getStatus().getDescription()).isEqualTo("An unexpected error occurred");
        assertThat(errorInfoOf(e).getReason()).isEqualTo("INTERNAL_ERROR");
    }
}
