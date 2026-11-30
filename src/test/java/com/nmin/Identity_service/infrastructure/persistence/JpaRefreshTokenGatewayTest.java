package com.nmin.Identity_service.infrastructure.persistence;

import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway.RotatedRefreshToken;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.auth.exception.TokenExpiredException;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.infrastructure.persistence.entity.UserEntity;
import com.nmin.Identity_service.infrastructure.persistence.repository.UserJpaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Real gateways on H2: rotation, theft detection, expiry, hashing and the DB-backed token version. */
@SpringBootTest
@AutoConfigureTestGrpcTransport
@ActiveProfiles("test")
class JpaRefreshTokenGatewayTest {

    @Autowired
    RefreshTokenGateway refreshTokenGateway;

    @Autowired
    TokenVersionGateway tokenVersionGateway;

    @Autowired
    UserJpaRepository userJpaRepository;

    @Autowired
    JdbcTemplate jdbc;

    private final UUID userId = UUID.randomUUID();

    private int activeTokens(UUID user) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ? AND revoked_at IS NULL", Integer.class, user);
    }

    @Test
    void issue_storesOnlyTheSha256HashOfTheOpaqueToken() {
        String raw = refreshTokenGateway.issue(userId);

        assertThat(raw).matches("[A-Za-z0-9_-]{43}"); // 256 bits, base64url, no padding
        List<String> hashes = jdbc.queryForList("SELECT token_hash FROM refresh_tokens WHERE user_id = ?", String.class, userId);
        assertThat(hashes).hasSize(1);
        assertThat(hashes.get(0)).matches("[0-9a-f]{64}").doesNotContain(raw);
    }

    @Test
    void rotate_revokesTheOldTokenLinksItToTheNewOneAndKeepsTheFamily() {
        String first = refreshTokenGateway.issue(userId);

        RotatedRefreshToken rotated = refreshTokenGateway.rotate(first);

        assertThat(rotated.userId()).isEqualTo(userId);
        assertThat(rotated.newToken()).isNotEqualTo(first);
        assertThat(activeTokens(userId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT family_id) FROM refresh_tokens WHERE user_id = ?", Integer.class, userId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ? AND revoked_at IS NOT NULL AND replaced_by IS NOT NULL",
                Integer.class, userId)).isEqualTo(1);
        // the successor rotates again
        assertThat(refreshTokenGateway.rotate(rotated.newToken()).userId()).isEqualTo(userId);
    }

    @Test
    void reuseOfARotatedToken_revokesTheWholeFamilyAndRejectsEvenTheLatestToken() {
        String first = refreshTokenGateway.issue(userId);
        String second = refreshTokenGateway.rotate(first).newToken();
        String third = refreshTokenGateway.rotate(second).newToken();

        assertThatThrownBy(() -> refreshTokenGateway.rotate(first)).isInstanceOf(InvalidTokenException.class);

        assertThat(activeTokens(userId)).isZero(); // the revocation was committed despite the exception
        assertThatThrownBy(() -> refreshTokenGateway.rotate(third)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void reuse_doesNotTouchOtherFamiliesOfTheSameUser() {
        String deviceA = refreshTokenGateway.issue(userId);
        String deviceB = refreshTokenGateway.issue(userId);
        refreshTokenGateway.rotate(deviceA);

        assertThatThrownBy(() -> refreshTokenGateway.rotate(deviceA)).isInstanceOf(InvalidTokenException.class);

        assertThat(activeTokens(userId)).isEqualTo(1);
        assertThat(refreshTokenGateway.rotate(deviceB).userId()).isEqualTo(userId);
    }

    @Test
    void rotate_withExpiredToken_throwsTokenExpiredAndIssuesNothing() {
        String raw = refreshTokenGateway.issue(userId);
        jdbc.update("UPDATE refresh_tokens SET expires_at = ? WHERE user_id = ?",
                Timestamp.from(Instant.now().minusSeconds(60)), userId);

        assertThatThrownBy(() -> refreshTokenGateway.rotate(raw)).isInstanceOf(TokenExpiredException.class);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ?", Integer.class, userId)).isEqualTo(1);
    }

    @Test
    void rotate_withUnknownOrJunkToken_isRejected() {
        assertThatThrownBy(() -> refreshTokenGateway.rotate("not-a-real-token")).isInstanceOf(InvalidTokenException.class);
        assertThatThrownBy(() -> refreshTokenGateway.rotate("x".repeat(500))).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void revoke_byOwner_revokesAndIsIdempotent_butRejectsAnotherUser() {
        String raw = refreshTokenGateway.issue(userId);

        assertThatThrownBy(() -> refreshTokenGateway.revoke(raw, UUID.randomUUID())).isInstanceOf(InvalidTokenException.class);
        assertThat(activeTokens(userId)).isEqualTo(1);

        refreshTokenGateway.revoke(raw, userId);
        refreshTokenGateway.revoke(raw, userId);

        assertThat(activeTokens(userId)).isZero();
        assertThatThrownBy(() -> refreshTokenGateway.rotate(raw)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void revokeAll_revokesEveryActiveTokenOfTheUserOnly() {
        UUID other = UUID.randomUUID();
        refreshTokenGateway.issue(userId);
        refreshTokenGateway.issue(userId);
        refreshTokenGateway.issue(other);

        refreshTokenGateway.revokeAll(userId);

        assertThat(activeTokens(userId)).isZero();
        assertThat(activeTokens(other)).isEqualTo(1);
    }

    @Test
    void concurrentRotationOfTheSameToken_succeedsAtMostOnce() throws Exception {
        String raw = refreshTokenGateway.issue(userId);
        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                results.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    try {
                        refreshTokenGateway.rotate(raw);
                        return true;
                    } catch (InvalidTokenException e) {
                        return false;
                    }
                }));
            }
            ready.await();
            go.countDown();
            int successes = 0;
            for (Future<Boolean> result : results) {
                if (result.get(30, TimeUnit.SECONDS)) {
                    successes++;
                }
            }
            assertThat(successes).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        // the losers looked like reuse, so the family ends up fully revoked
        assertThat(activeTokens(userId)).isZero();
    }

    @Test
    void tokenVersion_startsAtZeroAndEveryIncrementIsVisible() {
        UserEntity user = new UserEntity();
        user.setUserId(UUID.randomUUID());
        user.setAuthId(UUID.randomUUID());
        user.setEmail("tv-" + UUID.randomUUID() + "@example.com");
        user.setUsername("tv_" + UUID.randomUUID().toString().substring(0, 8));
        user.setStatus("ACTIVE");
        userJpaRepository.saveAndFlush(user);

        assertThat(tokenVersionGateway.current(user.getUserId())).isZero();
        assertThat(tokenVersionGateway.increment(user.getUserId())).isEqualTo(1L);
        assertThat(tokenVersionGateway.increment(user.getUserId())).isEqualTo(2L);
        assertThat(tokenVersionGateway.current(user.getUserId())).isEqualTo(2L);
    }

    @Test
    void tokenVersion_ofUnknownUser_throwsUserNotFound() {
        UUID ghost = UUID.randomUUID();

        assertThatThrownBy(() -> tokenVersionGateway.current(ghost)).isInstanceOf(UserNotFoundException.class);
        assertThatThrownBy(() -> tokenVersionGateway.increment(ghost)).isInstanceOf(UserNotFoundException.class);
    }
}
