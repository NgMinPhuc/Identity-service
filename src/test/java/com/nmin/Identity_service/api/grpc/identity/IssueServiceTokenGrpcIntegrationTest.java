package com.nmin.Identity_service.api.grpc.identity;

import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jwt.SignedJWT;
import com.nmin.identity.grpc.GetJwksRequest;
import com.nmin.identity.grpc.IdentityServiceGrpc;
import com.nmin.identity.grpc.IssueServiceTokenRequest;
import com.nmin.identity.grpc.IssueServiceTokenResponse;
import com.nmin.identity.grpc.ValidateTokenRequest;
import com.nmin.identity.grpc.ValidateTokenResponse;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        // BCrypt hash of "test-service-secret" (cost 4 for fast test execution)
        "service-auth.clients.interview-service=$2a$04$n/tR4y6n1fN6vR8iS5k3Ke4v6x0G2F4mG7o8K8Q8W8E8R8T8Y8U8a"
})
@AutoConfigureTestGrpcTransport
@ActiveProfiles("test")
class IssueServiceTokenGrpcIntegrationTest {

    @Autowired
    GrpcChannelFactory channelFactory;

    @Autowired
    org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    @Autowired
    com.nmin.Identity_service.infrastructure.security.ServiceClientProperties serviceClientProperties;

    @Test
    void issueServiceToken_withValidCredentials_returnsFiveMinServiceJwtVerifiedByJwks() throws Exception {
        serviceClientProperties.getClients().put("interview-service", passwordEncoder.encode("test-service-secret"));

        var channel = channelFactory.createChannel("test");
        var identity = IdentityServiceGrpc.newBlockingStub(channel);

        IssueServiceTokenResponse resp = identity.issueServiceToken(IssueServiceTokenRequest.newBuilder()
                .setClientId("interview-service")
                .setClientSecret("test-service-secret")
                .build());

        assertThat(resp.getExpiresIn()).isEqualTo(300L);
        assertThat(resp.getTokenType()).isEqualTo("Bearer");

        JWKSet jwks = JWKSet.parse(identity.getJwks(GetJwksRequest.getDefaultInstance()).getJwksJson());
        SignedJWT jwt = SignedJWT.parse(resp.getAccessToken());
        var key = jwks.getKeyByKeyId(jwt.getHeader().getKeyID());
        assertThat(key).isNotNull();
        assertThat(jwt.verify(new RSASSAVerifier(key.toRSAKey()))).isTrue();
        assertThat(jwt.getJWTClaimsSet().getStringListClaim("roles")).containsExactly("SERVICE");

        ValidateTokenResponse validated = identity.validateToken(
                ValidateTokenRequest.newBuilder().setToken(resp.getAccessToken()).build());
        assertThat(validated.getValid()).isTrue();
        assertThat(validated.getRolesList()).containsExactly("SERVICE");
    }

    @Test
    void issueServiceToken_withWrongSecret_returnsUnauthenticated() {
        serviceClientProperties.getClients().put("interview-service", passwordEncoder.encode("test-service-secret"));

        var channel = channelFactory.createChannel("test");
        var identity = IdentityServiceGrpc.newBlockingStub(channel);

        assertThatThrownBy(() -> identity.issueServiceToken(IssueServiceTokenRequest.newBuilder()
                .setClientId("interview-service")
                .setClientSecret("wrong-secret")
                .build()))
                .isInstanceOf(StatusRuntimeException.class)
                .extracting(e -> ((StatusRuntimeException) e).getStatus().getCode())
                .isEqualTo(Status.Code.UNAUTHENTICATED);
    }
}
