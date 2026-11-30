package com.nmin.Identity_service.infrastructure.grpc;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "purge-clients")
public class PurgeClientProperties {

    /** gRPC target (host:port) for Interview service (:8102 per ADR-0002). */
    private String interviewTarget = "localhost:8102";

    /** gRPC target (host:port) for CV service (:8104 per ADR-0002). */
    private String cvTarget = "localhost:8104";

    /** Per-RPC deadline in seconds for PurgeUser calls. */
    private long deadlineSeconds = 5L;
}
