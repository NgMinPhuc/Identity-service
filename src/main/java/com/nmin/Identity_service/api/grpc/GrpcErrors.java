package com.nmin.Identity_service.api.grpc;

import com.google.protobuf.Any;
import com.google.rpc.ErrorInfo;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.exception.ErrorCode;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

/**
 * Builds every error this service returns: a canonical gRPC status plus
 * {@code google.rpc.ErrorInfo{reason=<stable code>, domain="mydream"}} in the status details
 * (docs/api-gateway/TRAEFIK.md section 2). The only place that maps domain error codes to gRPC codes.
 */
@Slf4j
public final class GrpcErrors {

    public static final String ERROR_DOMAIN = "mydream";

    public static final String REASON_UNAUTHENTICATED = "UNAUTHENTICATED";
    public static final String REASON_PERMISSION_DENIED = "PERMISSION_DENIED";
    public static final String REASON_RATE_LIMIT_EXCEEDED = AuthErrorCode.RATE_LIMIT_EXCEEDED.name();
    public static final String REASON_INTERNAL = "INTERNAL_ERROR";

    private static final String INTERNAL_MESSAGE = "An unexpected error occurred";

    private static final Map<ErrorCode, Status.Code> CODES = Map.ofEntries(
            Map.entry(AuthErrorCode.VALIDATION_FAILED, Status.Code.INVALID_ARGUMENT),
            Map.entry(AuthErrorCode.INVALID_CREDENTIALS, Status.Code.UNAUTHENTICATED),
            Map.entry(AuthErrorCode.EMAIL_ALREADY_EXISTS, Status.Code.ALREADY_EXISTS),
            Map.entry(AuthErrorCode.AUTH_NOT_FOUND, Status.Code.NOT_FOUND),
            Map.entry(AuthErrorCode.INVALID_TOKEN, Status.Code.UNAUTHENTICATED),
            Map.entry(AuthErrorCode.TOKEN_EXPIRED, Status.Code.UNAUTHENTICATED),
            Map.entry(AuthErrorCode.RATE_LIMIT_EXCEEDED, Status.Code.RESOURCE_EXHAUSTED),
            Map.entry(AuthErrorCode.ACCOUNT_SUSPENDED, Status.Code.PERMISSION_DENIED),
            Map.entry(AuthErrorCode.ACCOUNT_CREATED_LOGIN_FAILED, Status.Code.UNAVAILABLE),
            Map.entry(UserErrorCode.VALIDATION_FAILED, Status.Code.INVALID_ARGUMENT),
            Map.entry(UserErrorCode.USER_NOT_FOUND, Status.Code.NOT_FOUND),
            Map.entry(UserErrorCode.USERNAME_ALREADY_EXISTS, Status.Code.ALREADY_EXISTS),
            Map.entry(UserErrorCode.INVALID_PAGE_SIZE, Status.Code.INVALID_ARGUMENT),
            Map.entry(UserErrorCode.INVALID_PAGE_NUMBER, Status.Code.INVALID_ARGUMENT),
            Map.entry(UserErrorCode.PERMISSION_DENIED, Status.Code.PERMISSION_DENIED),
            Map.entry(UserErrorCode.ROLE_NOT_FOUND, Status.Code.NOT_FOUND),
            Map.entry(UserErrorCode.CANNOT_CHANGE_OWN_ROLE, Status.Code.PERMISSION_DENIED),
            Map.entry(UserErrorCode.CANNOT_DISABLE_OWN_ACCOUNT, Status.Code.PERMISSION_DENIED),
            Map.entry(UserErrorCode.LAST_ACTIVE_ADMIN, Status.Code.FAILED_PRECONDITION),
            Map.entry(UserErrorCode.DOWNSTREAM_UNAVAILABLE, Status.Code.UNAVAILABLE));

    private GrpcErrors() {
    }

    /** gRPC code for a domain error code; an unmapped code is a programming error and becomes INTERNAL. */
    public static Status.Code codeOf(ErrorCode errorCode) {
        Status.Code code = CODES.get(errorCode);
        if (code == null) {
            log.error("No gRPC status mapped for error code {}", errorCode.name());
            return Status.Code.INTERNAL;
        }
        return code;
    }

    public static StatusRuntimeException from(IdentityException e) {
        Status.Code code = codeOf(e.getErrorCode());
        if (code == Status.Code.INTERNAL) {
            return of(code, REASON_INTERNAL, INTERNAL_MESSAGE);
        }
        return of(code, e.getErrorCode().name(), e.getMessage());
    }

    public static StatusRuntimeException unauthenticated(String message) {
        return of(Status.Code.UNAUTHENTICATED, REASON_UNAUTHENTICATED, message);
    }

    public static StatusRuntimeException permissionDenied(String message) {
        return of(Status.Code.PERMISSION_DENIED, REASON_PERMISSION_DENIED, message);
    }

    public static StatusRuntimeException internal() {
        return of(Status.Code.INTERNAL, REASON_INTERNAL, INTERNAL_MESSAGE);
    }

    public static StatusRuntimeException of(Status.Code code, String reason, String message) {
        ErrorInfo info = ErrorInfo.newBuilder().setReason(reason).setDomain(ERROR_DOMAIN).build();
        com.google.rpc.Status status = com.google.rpc.Status.newBuilder()
                .setCode(code.value())
                .setMessage(message == null ? "" : message)
                .addDetails(Any.pack(info))
                .build();
        return StatusProto.toStatusRuntimeException(status);
    }

    /** Closes a call from an interceptor (which runs outside {@code @GrpcAdvice}) with the same error format. */
    public static void close(ServerCall<?, ?> call, StatusRuntimeException error) {
        Metadata trailers = Status.trailersFromThrowable(error);
        call.close(Status.fromThrowable(error), trailers == null ? new Metadata() : trailers);
    }
}
