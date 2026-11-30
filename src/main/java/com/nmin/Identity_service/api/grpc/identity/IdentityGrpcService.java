package com.nmin.Identity_service.api.grpc.identity;

import com.nmin.Identity_service.application.auth.command.IssueServiceTokenCommand;
import com.nmin.Identity_service.application.auth.result.IssueServiceTokenResult;
import com.nmin.Identity_service.application.auth.result.ValidatedToken;
import com.nmin.Identity_service.application.auth.usecase.GetJwksUseCase;
import com.nmin.Identity_service.application.auth.usecase.IssueServiceTokenUseCase;
import com.nmin.Identity_service.application.auth.usecase.ValidateTokenUseCase;
import com.nmin.Identity_service.application.user.result.GetProfileResult;
import com.nmin.Identity_service.application.user.usecase.GetUserInfoUseCase;
import com.nmin.Identity_service.domain.auth.exception.TokenExpiredException;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.identity.grpc.GetJwksRequest;
import com.nmin.identity.grpc.GetJwksResponse;
import com.nmin.identity.grpc.GetUserInfoRequest;
import com.nmin.identity.grpc.GetUserInfoResponse;
import com.nmin.identity.grpc.IdentityServiceGrpc;
import com.nmin.identity.grpc.IssueServiceTokenRequest;
import com.nmin.identity.grpc.IssueServiceTokenResponse;
import com.nmin.identity.grpc.ValidateTokenRequest;
import com.nmin.identity.grpc.ValidateTokenResponse;
import io.grpc.stub.StreamObserver;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.grpc.server.service.GrpcService;

import java.util.UUID;

/**
 * Internal gRPC service for other platform services; Traefik does not route it.
 *
 * ValidateToken: token checks live in {@link ValidateTokenUseCase}; a rejected token is reported as
 *                {@code valid=false} + reason, never as a gRPC error.
 * GetJwks:       public JWK set for local verification, no JWT required.
 * GetUserInfo:   user profile + roles + permissions; errors go through {@code GrpcExceptionHandler}.
 */
@Slf4j
@GrpcService
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class IdentityGrpcService extends IdentityServiceGrpc.IdentityServiceImplBase {

    ValidateTokenUseCase validateTokenUseCase;
    GetUserInfoUseCase getUserInfoUseCase;
    GetJwksUseCase getJwksUseCase;
    IssueServiceTokenUseCase issueServiceTokenUseCase;
    IdentityGrpcMapper mapper;

    @Override
    public void validateToken(ValidateTokenRequest request,
                              StreamObserver<ValidateTokenResponse> responseObserver) {
        responseObserver.onNext(validate(request.getToken()));
        responseObserver.onCompleted();
    }

    private ValidateTokenResponse validate(String token) {
        try {
            ValidatedToken validated = validateTokenUseCase.execute(token);
            return mapper.toValidResponse(
                    validated.userId() != null ? validated.userId().toString() : "",
                    validated.email(),
                    validated.username(),
                    validated.roles(),
                    validated.permissions(),
                    validated.expiresAt());
        } catch (TokenExpiredException e) {
            log.warn("ValidateToken: token expired");
            return mapper.toInvalidResponse("Token has expired");
        } catch (IdentityException e) {
            log.warn("ValidateToken: rejected ({})", e.getErrorCode().name());
            return mapper.toInvalidResponse(e.getMessage());
        } catch (RuntimeException e) {
            // fail closed: callers treat valid=false as "do not serve"
            log.error("ValidateToken: unexpected error", e);
            return mapper.toInvalidResponse("Token validation failed");
        }
    }

    @Override
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('ROLE_GATEWAY')")
    public void getUserInfo(GetUserInfoRequest request,
                            StreamObserver<GetUserInfoResponse> responseObserver) {
        GetProfileResult info = getUserInfoUseCase.execute(parseUserId(request.getUserId()));
        responseObserver.onNext(mapper.toGetUserInfoResponse(
                info.userId().toString(),
                info.email(),
                info.username(),
                info.fullName(),
                info.status(),
                info.roles(),
                info.permissions()));
        responseObserver.onCompleted();
    }

    /** Public: carries only public keys and needs no JWT. */
    @Override
    public void getJwks(GetJwksRequest request, StreamObserver<GetJwksResponse> responseObserver) {
        responseObserver.onNext(GetJwksResponse.newBuilder().setJwksJson(getJwksUseCase.execute()).build());
        responseObserver.onCompleted();
    }

    /** Public: authenticates internal callers by client_id + client_secret and issues a 5-min SERVICE token. */
    @Override
    public void issueServiceToken(IssueServiceTokenRequest request,
                                  StreamObserver<IssueServiceTokenResponse> responseObserver) {
        IssueServiceTokenResult result = issueServiceTokenUseCase.execute(
                new IssueServiceTokenCommand(request.getClientId(), request.getClientSecret()));
        responseObserver.onNext(IssueServiceTokenResponse.newBuilder()
                .setAccessToken(result.accessToken())
                .setExpiresIn(result.expiresIn())
                .setTokenType(result.tokenType())
                .build());
        responseObserver.onCompleted();
    }

    private UUID parseUserId(String rawUserId) {
        if (rawUserId == null || rawUserId.isBlank()) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "user_id is required");
        }
        try {
            return UUID.fromString(rawUserId);
        } catch (IllegalArgumentException e) {
            throw new IdentityException(UserErrorCode.VALIDATION_FAILED, "user_id must be a valid UUID");
        }
    }
}
