package com.nmin.Identity_service.api.grpc.shared;

import com.ngminphuc.interview.proto.common.PageRequest;
import com.ngminphuc.interview.proto.common.Role;
import com.ngminphuc.interview.proto.identity.Jwk;
import com.ngminphuc.interview.proto.identity.ListUsersRequest;
import com.ngminphuc.interview.proto.identity.ListUsersResponse;
import com.ngminphuc.interview.proto.identity.UserStatus;
import com.nmin.Identity_service.application.user.command.ListUsersCommand;
import com.nmin.Identity_service.application.user.result.ListUsersResult;
import com.nmin.Identity_service.application.user.result.UserSummary;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SharedIdentityGrpcMapperTest {

    private final SharedIdentityGrpcMapper mapper = new SharedIdentityGrpcMapper();

    @Test
    void mapPrimaryRole_respectsPriorityAdminOverServiceOverCandidate() {
        assertThat(mapper.mapPrimaryRole(List.of("USER", "SERVICE", "ADMIN"), null)).isEqualTo(Role.ROLE_ADMIN);
        assertThat(mapper.mapPrimaryRole(List.of("USER", "SERVICE"), null)).isEqualTo(Role.ROLE_SERVICE);
        assertThat(mapper.mapPrimaryRole(List.of("USER"), null)).isEqualTo(Role.ROLE_CANDIDATE);
        assertThat(mapper.mapPrimaryRole(List.of(), "ADMIN")).isEqualTo(Role.ROLE_ADMIN);
        assertThat(mapper.mapPrimaryRole(List.of(), null)).isEqualTo(Role.ROLE_UNSPECIFIED);
    }

    @Test
    void mapStatus_mapsDomainStatusesToProto() {
        assertThat(mapper.mapStatus("ACTIVE")).isEqualTo(UserStatus.USER_STATUS_ACTIVE);
        assertThat(mapper.mapStatus("INACTIVE")).isEqualTo(UserStatus.USER_STATUS_DISABLED);
        assertThat(mapper.mapStatus("BANNED")).isEqualTo(UserStatus.USER_STATUS_DISABLED);
        assertThat(mapper.mapStatus("DELETED")).isEqualTo(UserStatus.USER_STATUS_DELETED);
        assertThat(mapper.mapStatus(null)).isEqualTo(UserStatus.USER_STATUS_UNSPECIFIED);
    }

    @Test
    void listUsersPagination_roundTripsPageToken() {
        List<UserSummary> summaries = List.of(
                new UserSummary(UUID.randomUUID(), "u1", "u1@x.com", "User One", "ACTIVE", List.of("USER"), LocalDateTime.now()),
                new UserSummary(UUID.randomUUID(), "u2", "u2@x.com", "User Two", "INACTIVE", List.of("ADMIN"), LocalDateTime.now())
        );

        ListUsersResponse firstPage = mapper.toListUsersResponse(new ListUsersResult(summaries, 5), 0, 2);
        assertThat(firstPage.getUsersCount()).isEqualTo(2);
        assertThat(firstPage.getPage().getTotalSize()).isEqualTo(5);
        assertThat(firstPage.getPage().getNextPageToken()).isNotBlank();

        ListUsersCommand nextCmd = mapper.toListUsersCommand(ListUsersRequest.newBuilder()
                .setPage(PageRequest.newBuilder()
                        .setPageSize(2)
                        .setPageToken(firstPage.getPage().getNextPageToken())
                        .build())
                .setRoleFilter(Role.ROLE_ADMIN)
                .setStatusFilter(UserStatus.USER_STATUS_DISABLED)
                .setQuery("alice")
                .build());

        assertThat(nextCmd.page()).isEqualTo(1);
        assertThat(nextCmd.size()).isEqualTo(2);
        assertThat(nextCmd.roleFilter()).isEqualTo("ADMIN");
        assertThat(nextCmd.statusFilter()).isEqualTo("INACTIVE");
        assertThat(nextCmd.search()).isEqualTo("alice");
    }

    @Test
    void toListUsersCommand_rejectsInvalidPageToken() {
        assertThatThrownBy(() -> mapper.toListUsersCommand(ListUsersRequest.newBuilder()
                .setPage(PageRequest.newBuilder().setPageToken("not-valid-base64!").build())
                .build()))
                .isInstanceOf(IdentityException.class);
    }

    @Test
    void toListUsersCommand_rejectsLegacyUnprefixedOffsetToken() {
        String legacyToken = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("20".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThatThrownBy(() -> mapper.toListUsersCommand(ListUsersRequest.newBuilder()
                .setPage(PageRequest.newBuilder().setPageToken(legacyToken).build())
                .build()))
                .isInstanceOf(IdentityException.class);
    }

    @Test
    void listUsersPagination_preservesOffsetWhenPageSizeChanges() {
        List<UserSummary> summaries = List.of(
                new UserSummary(UUID.randomUUID(), "u1", "u1@x.com", "User One", "ACTIVE", List.of("USER"), LocalDateTime.now()),
                new UserSummary(UUID.randomUUID(), "u2", "u2@x.com", "User Two", "ACTIVE", List.of("USER"), LocalDateTime.now())
        );

        ListUsersResponse firstPage = mapper.toListUsersResponse(new ListUsersResult(summaries, 10), 0L);
        ListUsersCommand nextCmd = mapper.toListUsersCommand(ListUsersRequest.newBuilder()
                .setPage(PageRequest.newBuilder()
                        .setPageSize(5)
                        .setPageToken(firstPage.getPage().getNextPageToken())
                        .build())
                .build());

        assertThat(nextCmd.resolvedOffset()).isEqualTo(2L);
        assertThat(nextCmd.size()).isEqualTo(5);
    }

    @Test
    void parseJwks_extractsRsaPublicKeyFields() throws Exception {
        RSAKey key = new RSAKeyGenerator(2048)
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(JWSAlgorithm.RS256)
                .keyID("test-kid-1")
                .generate();
        String jwksJson = new JWKSet(key.toPublicJWK()).toString();
        List<Jwk> keys = mapper.parseJwks(jwksJson);

        assertThat(keys).hasSize(1);
        Jwk jwk = keys.get(0);
        assertThat(jwk.getKty()).isEqualTo("RSA");
        assertThat(jwk.getKid()).isEqualTo("test-kid-1");
        assertThat(jwk.getUse()).isEqualTo("sig");
        assertThat(jwk.getAlg()).isEqualTo("RS256");
        assertThat(jwk.getN()).isNotBlank();
        assertThat(jwk.getE()).isNotBlank();
    }
}
