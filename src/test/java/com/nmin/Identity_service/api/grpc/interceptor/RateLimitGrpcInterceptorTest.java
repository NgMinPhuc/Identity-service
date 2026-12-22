package com.nmin.Identity_service.api.grpc.interceptor;

import com.ngminphuc.interview.proto.identity.IdentityServiceGrpc;
import com.nmin.Identity_service.infrastructure.ratelimit.BucketRegistry;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.Status;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RateLimitGrpcInterceptorTest {

    private static final Metadata.Key<String> X_FORWARDED_FOR =
            Metadata.Key.of("X-Forwarded-For", Metadata.ASCII_STRING_MARSHALLER);

    private RateLimitGrpcInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new RateLimitGrpcInterceptor(new BucketRegistry(1000));
    }

    @Test
    void refresh_allows60RequestsPerMinuteAndRejects61st() {
        Metadata headers = headersWithIp("10.0.0.1");
        MethodDescriptor<?, ?> refreshMethod = IdentityServiceGrpc.getRefreshMethod();

        for (int i = 0; i < 60; i++) {
            ServerCall<Object, Object> call = mockCall(refreshMethod);
            ServerCallHandler<Object, Object> next = mockNext();
            interceptor.interceptCall(call, headers, next);
            verify(next, times(1)).startCall(call, headers);
            verify(call, never()).close(any(), any());
        }

        ServerCall<Object, Object> blockedCall = mockCall(refreshMethod);
        ServerCallHandler<Object, Object> blockedNext = mockNext();
        interceptor.interceptCall(blockedCall, headers, blockedNext);

        verify(blockedNext, never()).startCall(any(), any());
        ArgumentCaptor<Status> statusCaptor = ArgumentCaptor.forClass(Status.class);
        verify(blockedCall).close(statusCaptor.capture(), any());
        assertThat(statusCaptor.getValue().getCode()).isEqualTo(Status.Code.RESOURCE_EXHAUSTED);
    }

    @Test
    void login_stillLimitsTo10RequestsPerMinute_independentOfRefresh() {
        Metadata headers = headersWithIp("10.0.0.2");
        MethodDescriptor<?, ?> loginMethod = IdentityServiceGrpc.getLoginMethod();
        MethodDescriptor<?, ?> refreshMethod = IdentityServiceGrpc.getRefreshMethod();

        // Exhaust 15 refresh calls first — must not affect login's 10/min bucket
        for (int i = 0; i < 15; i++) {
            ServerCall<Object, Object> call = mockCall(refreshMethod);
            ServerCallHandler<Object, Object> next = mockNext();
            interceptor.interceptCall(call, headers, next);
            verify(next, times(1)).startCall(call, headers);
        }

        for (int i = 0; i < 10; i++) {
            ServerCall<Object, Object> call = mockCall(loginMethod);
            ServerCallHandler<Object, Object> next = mockNext();
            interceptor.interceptCall(call, headers, next);
            verify(next, times(1)).startCall(call, headers);
            verify(call, never()).close(any(), any());
        }

        ServerCall<Object, Object> blockedCall = mockCall(loginMethod);
        ServerCallHandler<Object, Object> blockedNext = mockNext();
        interceptor.interceptCall(blockedCall, headers, blockedNext);

        verify(blockedNext, never()).startCall(any(), any());
        ArgumentCaptor<Status> statusCaptor = ArgumentCaptor.forClass(Status.class);
        verify(blockedCall).close(statusCaptor.capture(), any());
        assertThat(statusCaptor.getValue().getCode()).isEqualTo(Status.Code.RESOURCE_EXHAUSTED);
    }

    private Metadata headersWithIp(String ip) {
        Metadata headers = new Metadata();
        headers.put(X_FORWARDED_FOR, ip);
        return headers;
    }

    @SuppressWarnings("unchecked")
    private ServerCall<Object, Object> mockCall(MethodDescriptor<?, ?> method) {
        ServerCall<Object, Object> call = mock(ServerCall.class);
        when(call.getMethodDescriptor()).thenReturn((MethodDescriptor<Object, Object>) method);
        return call;
    }

    @SuppressWarnings("unchecked")
    private ServerCallHandler<Object, Object> mockNext() {
        ServerCallHandler<Object, Object> next = mock(ServerCallHandler.class);
        when(next.startCall(any(), any())).thenReturn(new ServerCall.Listener<>() {});
        return next;
    }
}
