package com.nmin.Identity_service.api.grpc.interceptor;

import com.nmin.Identity_service.api.grpc.GrpcErrors;
import com.nmin.Identity_service.application.auth.result.ValidatedToken;
import com.nmin.Identity_service.application.auth.usecase.ValidateTokenUseCase;
import com.nmin.Identity_service.domain.exception.IdentityException;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.grpc.server.GlobalServerInterceptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Slf4j
@Component
@GlobalServerInterceptor
@Order(-1)
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class JwtAuthInterceptor implements ServerInterceptor {

    static final Metadata.Key<String> AUTHORIZATION_KEY =
            Metadata.Key.of("Authorization", Metadata.ASCII_STRING_MARSHALLER);
    static final Metadata.Key<String> INTERNAL_SERVICE_KEY =
            Metadata.Key.of("X-Internal-Service", Metadata.ASCII_STRING_MARSHALLER);

    ValidateTokenUseCase validateTokenUseCase;

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next) {

        String authHeader = headers.get(AUTHORIZATION_KEY);
        String internalHeader = headers.get(INTERNAL_SERVICE_KEY);

        // No token — set anonymous context or gateway context
        if (authHeader == null || !authHeader.toLowerCase(Locale.ROOT).startsWith("bearer ")) {
            SecurityContext ctx = SecurityContextHolder.createEmptyContext();
            if ("gateway".equals(internalHeader)) {
                var auth = new UsernamePasswordAuthenticationToken("gateway", null, 
                        List.of(new SimpleGrantedAuthority("ROLE_GATEWAY")));
                ctx.setAuthentication(auth);
            }
            return startCallWithContext(call, headers, next, ctx);
        }

        ValidatedToken token;
        try {
            token = validateTokenUseCase.execute(authHeader.substring("bearer ".length()).trim());
        } catch (IdentityException e) {
            log.warn("JWT auth failed: {}", e.getErrorCode().name());
            GrpcErrors.close(call, GrpcErrors.from(e));
            return new ServerCall.Listener<>() {};
        } catch (RuntimeException e) {
            // fail closed: DB trouble must never let an unchecked token through
            log.error("JWT auth failed unexpectedly", e);
            GrpcErrors.close(call, GrpcErrors.internal());
            return new ServerCall.Listener<>() {};
        }

        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
        token.roles().forEach(r -> authorities.add(new SimpleGrantedAuthority("ROLE_" + r)));
        token.permissions().forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));

        String principal = token.userId() != null ? token.userId().toString() : token.username();
        var authentication = new UsernamePasswordAuthenticationToken(principal, null, authorities);
        if (token.authId() != null) {
            authentication.setDetails(token.authId().toString());
        }
        SecurityContext ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(authentication);

        return startCallWithContext(call, headers, next, ctx);
    }

    private <ReqT, RespT> ServerCall.Listener<ReqT> startCallWithContext(
            ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next, SecurityContext ctx) {
        
        SecurityContextHolder.setContext(ctx);
        ServerCall.Listener<ReqT> listener;
        try {
            listener = next.startCall(call, headers);
        } finally {
            SecurityContextHolder.clearContext();
        }

        return new io.grpc.ForwardingServerCallListener.SimpleForwardingServerCallListener<ReqT>(listener) {
            @Override
            public void onMessage(ReqT message) {
                SecurityContextHolder.setContext(ctx);
                try {
                    super.onMessage(message);
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }

            @Override
            public void onHalfClose() {
                SecurityContextHolder.setContext(ctx);
                try {
                    super.onHalfClose();
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }

            @Override
            public void onCancel() {
                SecurityContextHolder.setContext(ctx);
                try {
                    super.onCancel();
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }

            @Override
            public void onComplete() {
                SecurityContextHolder.setContext(ctx);
                try {
                    super.onComplete();
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }

            @Override
            public void onReady() {
                SecurityContextHolder.setContext(ctx);
                try {
                    super.onReady();
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }
        };
    }
}
