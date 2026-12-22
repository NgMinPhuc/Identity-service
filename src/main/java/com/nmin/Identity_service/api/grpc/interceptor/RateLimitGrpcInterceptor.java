package com.nmin.Identity_service.api.grpc.interceptor;

import com.ngminphuc.interview.proto.identity.IdentityServiceGrpc;
import com.nmin.Identity_service.api.grpc.GrpcErrors;
import com.nmin.Identity_service.infrastructure.ratelimit.BucketRegistry;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.grpc.server.GlobalServerInterceptor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Set;

@Slf4j
@RequiredArgsConstructor
@Component
@GlobalServerInterceptor
@Order(-2)
public class RateLimitGrpcInterceptor implements ServerInterceptor {

    private static final long MAX_REQUESTS_PER_MINUTE = 10;
    private static final long REFRESH_MAX_REQUESTS_PER_MINUTE = 60;

    private static final Set<String> AUTH_RATE_LIMITED_METHODS = Set.of(
            IdentityServiceGrpc.getRegisterMethod().getFullMethodName(),
            IdentityServiceGrpc.getLoginMethod().getFullMethodName());

    private static final String REFRESH_METHOD =
            IdentityServiceGrpc.getRefreshMethod().getFullMethodName();

    private final BucketRegistry bucketRegistry;
    
    // IP header from API Gateway (e.g. X-Forwarded-For)
    private static final Metadata.Key<String> X_FORWARDED_FOR = Metadata.Key.of("X-Forwarded-For", Metadata.ASCII_STRING_MARSHALLER);
    private static final Metadata.Key<String> CLIENT_IP = Metadata.Key.of("Client-IP", Metadata.ASCII_STRING_MARSHALLER);

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call,
            Metadata headers,
            ServerCallHandler<ReqT, RespT> next) {
            
        String methodName = call.getMethodDescriptor().getFullMethodName();
        
        // Only the unauthenticated credential endpoints of identity.IdentityService are rate limited
        if (AUTH_RATE_LIMITED_METHODS.contains(methodName)) {
            String clientIp = resolveClientIp(headers);
            // Allow 10 requests per minute per IP for login/register
            String bucketKey = "rate_limit:" + clientIp;

            if (!bucketRegistry.tryConsume(bucketKey, MAX_REQUESTS_PER_MINUTE, Duration.ofMinutes(1))) {
                log.warn("Rate limit exceeded for IP: {}, method: {}", clientIp, methodName);
                GrpcErrors.close(call, GrpcErrors.of(Status.Code.RESOURCE_EXHAUSTED,
                        GrpcErrors.REASON_RATE_LIMIT_EXCEEDED, "Too many requests, please try again later."));
                return new ServerCall.Listener<ReqT>() {};
            }
        } else if (REFRESH_METHOD.equals(methodName)) {
            String clientIp = resolveClientIp(headers);
            // Allow 60 requests per minute per IP for token refresh (e.g. page reloads)
            String bucketKey = "rate_limit:refresh:" + clientIp;

            if (!bucketRegistry.tryConsume(bucketKey, REFRESH_MAX_REQUESTS_PER_MINUTE, Duration.ofMinutes(1))) {
                log.warn("Rate limit exceeded for IP: {}, method: {}", clientIp, methodName);
                GrpcErrors.close(call, GrpcErrors.of(Status.Code.RESOURCE_EXHAUSTED,
                        GrpcErrors.REASON_RATE_LIMIT_EXCEEDED, "Too many requests, please try again later."));
                return new ServerCall.Listener<ReqT>() {};
            }
        }

        return next.startCall(call, headers);
    }

    private String resolveClientIp(Metadata headers) {
        String ip = headers.get(X_FORWARDED_FOR);
        if (ip != null && !ip.isBlank()) {
            return ip.split(",")[0].trim();
        }
        ip = headers.get(CLIENT_IP);
        return (ip != null && !ip.isBlank()) ? ip.trim() : "unknown-ip";
    }
}
