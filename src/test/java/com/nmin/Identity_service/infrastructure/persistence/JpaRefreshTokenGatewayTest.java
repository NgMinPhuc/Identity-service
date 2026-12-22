package com.nmin.Identity_service.infrastructure.persistence;

import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway.RotatedRefreshToken;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.auth.exception.TokenExpiredException;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.infrastructure.persistence.entity.UserEntity;
import com.nmin.Identity_service.infrastructure.persistence.repository.UserJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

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

    @Autowired
    MutableClock clock;

    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void resetClock() {
        clock.reset(Instant.now());
    }

    @TestConfiguration
    static class ClockTestConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Instant.now());
        }
    }

    static class MutableClock extends Clock {
        private final AtomicReference<Instant> current;

        MutableClock(Instant initial) {
            this.current = new AtomicReference<>(initial);
        }

        void reset(Instant instant) {
            current.set(instant);
        }

        void advance(Duration duration) {
            current.updateAndGet(t -> t.plus(duration));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }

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
        clock.advance(Duration.ofSeconds(11));

        assertThatThrownBy(() -> refreshTokenGateway.rotate(deviceA)).isInstanceOf(InvalidTokenException.class);

        assertThat(activeTokens(userId)).isEqualTo(1);
        assertThat(refreshTokenGateway.rotate(deviceB).userId()).isEqualTo(userId);
    }

    @Test
    void reuseWithinGraceWindow_succeedsAndLostSuccessorNoLongerWorks() {
        String first = refreshTokenGateway.issue(userId);
        String lostSuccessor = refreshTokenGateway.rotate(first).newToken();

        clock.advance(Duration.ofSeconds(5));
        RotatedRefreshToken recovered = refreshTokenGateway.rotate(first);

        assertThat(recovered.userId()).isEqualTo(userId);
        assertThat(recovered.newToken()).isNotEqualTo(first).isNotEqualTo(lostSuccessor);
        assertThat(activeTokens(userId)).isEqualTo(1);
        // the recovered token works normally
        String next = refreshTokenGateway.rotate(recovered.newToken()).newToken();
        assertThat(next).isNotEqualTo(recovered.newToken());
        // presenting the lost successor fails and revokes the family
        assertThatThrownBy(() -> refreshTokenGateway.rotate(lostSuccessor)).isInstanceOf(InvalidTokenException.class);
        assertThat(activeTokens(userId)).isZero();
    }

    @Test
    void reuseWithinGraceWindow_twoLostResponsesInARowStillWork_andWindowDoesNotExtend() {
        String first = refreshTokenGateway.issue(userId);
        String lost1 = refreshTokenGateway.rotate(first).newToken();

        clock.advance(Duration.ofSeconds(4));
        String lost2 = refreshTokenGateway.rotate(first).newToken();
        assertThat(activeTokens(userId)).isEqualTo(1);

        clock.advance(Duration.ofSeconds(4)); // 8s since original rotation
        String recovered = refreshTokenGateway.rotate(first).newToken();
        assertThat(recovered).isNotEqualTo(lost1).isNotEqualTo(lost2);
        assertThat(activeTokens(userId)).isEqualTo(1);

        // 3s more = 11s since original rotation; window must NOT have extended
        clock.advance(Duration.ofSeconds(3));
        assertThatThrownBy(() -> refreshTokenGateway.rotate(first)).isInstanceOf(InvalidTokenException.class);
        assertThat(activeTokens(userId)).isZero();
        assertThatThrownBy(() -> refreshTokenGateway.rotate(recovered)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void reuseAfterGraceWindow_revokesTheWholeFamily() {
        String first = refreshTokenGateway.issue(userId);
        String second = refreshTokenGateway.rotate(first).newToken();

        clock.advance(Duration.ofSeconds(11));
        assertThatThrownBy(() -> refreshTokenGateway.rotate(first)).isInstanceOf(InvalidTokenException.class);

        assertThat(activeTokens(userId)).isZero();
        assertThatThrownBy(() -> refreshTokenGateway.rotate(second)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void reuseWithinGraceWindow_afterSuccessorWasUsed_revokesTheWholeFamily() {
        String first = refreshTokenGateway.issue(userId);
        String second = refreshTokenGateway.rotate(first).newToken();
        String third = refreshTokenGateway.rotate(second).newToken();

        clock.advance(Duration.ofSeconds(2));
        assertThatThrownBy(() -> refreshTokenGateway.rotate(first)).isInstanceOf(InvalidTokenException.class);

        assertThat(activeTokens(userId)).isZero();
        assertThatThrownBy(() -> refreshTokenGateway.rotate(third)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void reuseAfterLogout_withinGraceWindow_fails() {
        String raw = refreshTokenGateway.issue(userId);
        refreshTokenGateway.revoke(raw, userId);

        clock.advance(Duration.ofSeconds(2));
        assertThatThrownBy(() -> refreshTokenGateway.rotate(raw)).isInstanceOf(InvalidTokenException.class);
        assertThat(activeTokens(userId)).isZero();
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
            assertThat(successes).isEqualTo(threads);
        } finally {
            pool.shutdownNow();
        }
        // all concurrent rotations within the grace window serialize and leave exactly one active token
        assertThat(activeTokens(userId)).isEqualTo(1);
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
