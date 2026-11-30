package com.nmin.Identity_service.api.grpc.identity;

import com.nmin.Identity_service.api.grpc.TestClientIp;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jwt.SignedJWT;
import com.nmin.identity.grpc.AuthServiceGrpc;
import com.nmin.identity.grpc.GetJwksRequest;
import com.nmin.identity.grpc.IdentityServiceGrpc;
import com.nmin.identity.grpc.LoginRequest;
import com.nmin.identity.grpc.RegisterRequest;
import com.nmin.identity.grpc.ValidateTokenRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** End to end over the in-process transport: GetJwks needs no JWT and verifies what Login issued. */
@SpringBootTest
@AutoConfigureTestGrpcTransport
@ActiveProfiles("test")
class JwksGrpcIntegrationTest {

    @Autowired
    GrpcChannelFactory channelFactory;

    @Test
    void getJwks_isPublic_andItsKeyVerifiesALoginAccessToken() throws Exception {
        var channel = channelFactory.createChannel("test");
        var auth = AuthServiceGrpc.newBlockingStub(channel).withInterceptors(TestClientIp.unique());
        var identity = IdentityServiceGrpc.newBlockingStub(channel);
        String email = "jwks-" + UUID.randomUUID() + "@example.com";
        auth.register(RegisterRequest.newBuilder().setEmail(email).setPassword("SecurePass1!")
                .setUsername("u" + UUID.randomUUID().toString().replace("-", "").substring(0, 8))
                .setFullName("Jwks User").build());
        String accessToken = auth.login(LoginRequest.newBuilder().setEmail(email).setPassword("SecurePass1!").build())
                .getAccessToken();

        // no Authorization header at all
        JWKSet jwks = JWKSet.parse(identity.getJwks(GetJwksRequest.getDefaultInstance()).getJwksJson());

        SignedJWT jwt = SignedJWT.parse(accessToken);
        var key = jwks.getKeyByKeyId(jwt.getHeader().getKeyID());
        assertThat(key).as("JWKS contains the kid of the signing key").isNotNull();
        assertThat(jwt.verify(new RSASSAVerifier(key.toRSAKey()))).isTrue();
        // and Identity itself accepts it through the RSA path
        assertThat(identity.validateToken(ValidateTokenRequest.newBuilder().setToken(accessToken).build()).getValid()).isTrue();
    }
}
