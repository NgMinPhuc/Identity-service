package com.nmin.Identity_service.api.grpc;

import com.nmin.Identity_service.domain.exception.IdentityException;
import io.grpc.StatusRuntimeException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.grpc.server.advice.GrpcAdvice;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;

/**
 * Maps exceptions thrown by RPC methods to gRPC errors via {@link GrpcErrors}. The status for a domain
 * exception comes from its {@code ErrorCode}, so a new exception type needs no handler here, only an
 * entry in {@link GrpcErrors} (enforced by GrpcErrorsTest).
 */
@Slf4j
@GrpcAdvice
public class GrpcExceptionHandler {

    @org.springframework.grpc.server.advice.GrpcExceptionHandler(IdentityException.class)
    public StatusRuntimeException handleIdentityException(IdentityException e) {
        log.warn("Identity domain error: {}", e.getErrorCode().name());
        return GrpcErrors.from(e);
    }

    // Thrown by @PreAuthorize when there is no authenticated caller
    @org.springframework.grpc.server.advice.GrpcExceptionHandler(AuthenticationException.class)
    public StatusRuntimeException handleAuthenticationException(AuthenticationException e) {
        log.warn("Authentication failed: {}", e.getMessage());
        return GrpcErrors.unauthenticated("Authentication is required");
    }

    // Thrown by @PreAuthorize when the caller lacks the required authority
    @org.springframework.grpc.server.advice.GrpcExceptionHandler(AccessDeniedException.class)
    public StatusRuntimeException handleAccessDeniedException(AccessDeniedException e) {
        log.warn("Access denied: {}", e.getMessage());
        return GrpcErrors.permissionDenied("You do not have permission to access this resource");
    }

    @org.springframework.grpc.server.advice.GrpcExceptionHandler(Exception.class)
    public StatusRuntimeException handleUnexpected(Exception e) {
        log.error("Unexpected error in gRPC handler", e);
        return GrpcErrors.internal();
    }
}
