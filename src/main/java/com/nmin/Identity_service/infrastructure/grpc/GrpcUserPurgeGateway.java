package com.nmin.Identity_service.infrastructure.grpc;

import com.nmin.Identity_service.application.auth.gateway.TokenGateway;
import com.nmin.Identity_service.application.user.gateway.UserPurgeGateway;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.purge.grpc.PurgeServiceGrpc;
import com.nmin.purge.grpc.PurgeUserRequest;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.MetadataUtils;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@EnableConfigurationProperties(PurgeClientProperties.class)
public class GrpcUserPurgeGateway implements UserPurgeGateway {

    private static final Metadata.Key<String> AUTHORIZATION_KEY =
            Metadata.Key.of("Authorization", Metadata.ASCII_STRING_MARSHALLER);

    private final PurgeClientProperties properties;
    private final TokenGateway tokenGateway;
    private volatile ManagedChannel interviewChannel;
    private volatile ManagedChannel cvChannel;

    public GrpcUserPurgeGateway(PurgeClientProperties properties, TokenGateway tokenGateway) {
        this.properties = properties;
        this.tokenGateway = tokenGateway;
    }

    @Override
    public void purgeInterviewAndCv(UUID userId) {
        String serviceToken = tokenGateway.generateServiceToken("identity-service");
        purgeTarget("interview", getInterviewChannel(), userId, serviceToken);
        purgeTarget("cv", getCvChannel(), userId, serviceToken);
    }

    private void purgeTarget(String serviceName, ManagedChannel channel, UUID userId, String serviceToken) {
        Metadata headers = new Metadata();
        headers.put(AUTHORIZATION_KEY, "Bearer " + serviceToken);

        PurgeServiceGrpc.PurgeServiceBlockingStub stub = PurgeServiceGrpc.newBlockingStub(channel)
                .withDeadlineAfter(properties.getDeadlineSeconds(), TimeUnit.SECONDS)
                .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers));

        try {
            stub.purgeUser(PurgeUserRequest.newBuilder().setUserId(userId.toString()).build());
        } catch (StatusRuntimeException e) {
            log.warn("PurgeUser failed on {} service (status={}): {}", serviceName, e.getStatus().getCode(), e.getMessage());
            throw new IdentityException(
                    UserErrorCode.DOWNSTREAM_UNAVAILABLE,
                    "Failed to purge " + serviceName + " data; please retry");
        } catch (RuntimeException e) {
            log.error("Unexpected error calling PurgeUser on {} service", serviceName, e);
            throw new IdentityException(
                    UserErrorCode.DOWNSTREAM_UNAVAILABLE,
                    "Failed to purge " + serviceName + " data; please retry");
        }
    }

    private ManagedChannel getInterviewChannel() {
        if (interviewChannel == null) {
            synchronized (this) {
                if (interviewChannel == null) {
                    interviewChannel = ManagedChannelBuilder.forTarget(properties.getInterviewTarget())
                            .usePlaintext()
                            .build();
                }
            }
        }
        return interviewChannel;
    }

    private ManagedChannel getCvChannel() {
        if (cvChannel == null) {
            synchronized (this) {
                if (cvChannel == null) {
                    cvChannel = ManagedChannelBuilder.forTarget(properties.getCvTarget())
                            .usePlaintext()
                            .build();
                }
            }
        }
        return cvChannel;
    }

    @PreDestroy
    public void shutdown() {
        shutdownChannel(interviewChannel);
        shutdownChannel(cvChannel);
    }

    private void shutdownChannel(ManagedChannel channel) {
        if (channel != null && !channel.isShutdown()) {
            channel.shutdown();
        }
    }
}
