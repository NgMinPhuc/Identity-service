package com.nmin.Identity_service.api.grpc.shared;

import com.ngminphuc.interview.proto.common.Role;
import com.ngminphuc.interview.proto.identity.IdentityServiceGrpc;
import com.ngminphuc.interview.proto.identity.ListUsersRequest;
import com.ngminphuc.interview.proto.identity.LoginRequest;
import com.ngminphuc.interview.proto.identity.LoginResponse;
import com.nmin.Identity_service.api.grpc.RbacFixture;
import com.nmin.Identity_service.api.grpc.TestClientIp;
import com.nmin.Identity_service.application.user.gateway.UserPurgeGateway;
import com.nmin.Identity_service.infrastructure.config.AdminBootstrapRunner;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;

/** Own in-memory database: the context seeds roles at startup, and create-drop must not wipe other contexts. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:bootstrapdb;DB_CLOSE_DELAY=-1;MODE=PostgreSQL")
@AutoConfigureTestGrpcTransport
@ActiveProfiles("test")
class AdminBootstrapIntegrationTest {

    private static final String EMAIL = "first.admin@example.com";
    private static final String PASSWORD = "BootstrapPass1!";

    @DynamicPropertySource
    static void bootstrapProperties(DynamicPropertyRegistry registry) {
        registry.add("admin-bootstrap.email", () -> EMAIL);
        registry.add("admin-bootstrap.password-hash", () -> new BCryptPasswordEncoder(4).encode(PASSWORD));
        registry.add("admin-bootstrap.display-name", () -> "First Admin");
    }

    /** The test profile has no Flyway, so the ADMIN role must exist before the bootstrap runner (lowest order) runs. */
    @TestConfiguration
    static class SeedRoles {
        @Bean
        @Order(0)
        ApplicationRunner seedRbac(JdbcTemplate jdbc) {
            return args -> RbacFixture.seed(jdbc);
        }
    }

    @Autowired
    GrpcChannelFactory channelFactory;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    AdminBootstrapRunner runner;

    @MockitoBean
    UserPurgeGateway userPurgeGateway;

    @Test
    void bootstrapTwice_leavesExactlyOneAdmin_whoCanLoginAndListUsers() throws Exception {
        runner.run(new DefaultApplicationArguments());
        runner.run(new DefaultApplicationArguments());

        assertThat(count("SELECT COUNT(*) FROM auth WHERE email = ?")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM users WHERE email = ?")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM auth_role ar JOIN auth a ON a.auth_id = ar.auth_id "
                + "JOIN role r ON r.role_id = ar.role_id WHERE a.email = ? AND r.name = 'ADMIN'")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT full_name FROM users WHERE email = ?", String.class, EMAIL))
                .isEqualTo("First Admin");

        var publicStub = IdentityServiceGrpc.newBlockingStub(channelFactory.createChannel("test"))
                .withInterceptors(TestClientIp.unique());
        LoginResponse login = publicStub.login(
                LoginRequest.newBuilder().setEmail(EMAIL).setPassword(PASSWORD).build());
        assertThat(login.getUser().getRole()).isEqualTo(Role.ROLE_ADMIN);

        var adminStub = IdentityServiceGrpc.newBlockingStub(channelFactory.createChannel("test"))
                .withInterceptors(TestClientIp.bearer(login.getTokens().getAccessToken()));
        assertThat(adminStub.listUsers(ListUsersRequest.newBuilder().setQuery(EMAIL).build()).getUsersList())
                .extracting(u -> u.getEmail())
                .containsExactly(EMAIL);
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class, EMAIL);
    }
}
