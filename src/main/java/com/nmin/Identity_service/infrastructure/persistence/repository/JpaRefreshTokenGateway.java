package com.nmin.Identity_service.infrastructure.persistence.repository;

import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.auth.exception.TokenExpiredException;
import com.nmin.Identity_service.infrastructure.persistence.entity.RefreshTokenEntity;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Refresh tokens in Postgres. Invariants: only SHA-256 hashes are stored; at most one non-revoked token per
 * family; a revoked token that is presented again revokes its whole family (theft detection), except within a
 * short grace window after rotation when its direct successor has not yet been used.
 */
@Slf4j
@Repository
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class JpaRefreshTokenGateway implements RefreshTokenGateway {

    static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(7);
    static final Duration ROTATION_GRACE_WINDOW = Duration.ofSeconds(10);
    private static final int TOKEN_BYTES = 32; // 256 bits
    private static final int MAX_TOKEN_LENGTH = 128; // raw tokens are 43 chars; reject junk before hashing

    private static final SecureRandom RANDOM = new SecureRandom();

    RefreshTokenJpaRepository repository;
    Clock clock;

    @Override
    @Transactional
    public String issue(UUID userId) {
        return insert(userId, UUID.randomUUID()).rawToken;
    }

    // noRollbackFor: the family revocation on reuse must be committed even though the call fails.
    @Override
    @Transactional(noRollbackFor = InvalidTokenException.class)
    public RotatedRefreshToken rotate(String rawToken) {
        Instant now = clock.instant();
        RefreshTokenEntity current = find(rawToken);

        if (current.getRevokedAt() != null) {
            RotatedRefreshToken graceRotated = tryRotateWithinGraceWindow(current, now);
            if (graceRotated != null) {
                return graceRotated;
            }
            int revoked = repository.revokeFamily(current.getFamilyId(), now);
            log.warn("Refresh token reuse detected for userId {}; revoked {} active token(s) of the family",
                    current.getUserId(), revoked);
            throw new InvalidTokenException("Token already used or revoked");
        }
        if (!current.getExpiresAt().isAfter(now)) {
            throw new TokenExpiredException();
        }

        Inserted next = insert(current.getUserId(), current.getFamilyId());
        current.setRevokedAt(now);
        current.setReplacedBy(next.id);
        current.setUpdatedAt(now);
        repository.saveAndFlush(current);
        return new RotatedRefreshToken(current.getUserId(), next.rawToken);
    }

    private RotatedRefreshToken tryRotateWithinGraceWindow(RefreshTokenEntity current, Instant now) {
        if (current.getReplacedBy() == null
                || !current.getExpiresAt().isAfter(now)
                || now.isAfter(current.getRevokedAt().plus(ROTATION_GRACE_WINDOW))) {
            return null;
        }
        RefreshTokenEntity successor = repository.findByIdForUpdate(current.getReplacedBy()).orElse(null);
        if (successor == null || successor.getRevokedAt() != null || !successor.getExpiresAt().isAfter(now)) {
            return null;
        }

        Inserted next = insert(current.getUserId(), current.getFamilyId());
        successor.setRevokedAt(now);
        successor.setUpdatedAt(now);
        current.setReplacedBy(next.id);
        current.setUpdatedAt(now);
        repository.save(successor);
        repository.saveAndFlush(current);
        log.info("Refresh token rotated within grace window for userId {}", current.getUserId());
        return new RotatedRefreshToken(current.getUserId(), next.rawToken);
    }

    @Override
    @Transactional
    public void revoke(String rawToken, UUID expectedUserId) {
        RefreshTokenEntity token = find(rawToken);
        if (!token.getUserId().equals(expectedUserId)) {
            throw new InvalidTokenException("Token ownership mismatch");
        }
        if (token.getRevokedAt() == null) {
            Instant now = clock.instant();
            token.setRevokedAt(now);
            token.setUpdatedAt(now);
            repository.save(token);
        }
    }

    @Override
    @Transactional
    public void revokeAll(UUID userId) {
        repository.revokeAllForUser(userId, clock.instant());
    }

    @Override
    @Transactional
    public void deleteAll(UUID userId) {
        repository.deleteAllByUserId(userId);
    }

    private RefreshTokenEntity find(String rawToken) {
        if (rawToken == null || rawToken.isBlank() || rawToken.length() > MAX_TOKEN_LENGTH) {
            throw new InvalidTokenException("Invalid refresh token");
        }
        return repository.findByTokenHashForUpdate(hash(rawToken))
                .orElseThrow(() -> new InvalidTokenException("Invalid refresh token"));
    }

    private Inserted insert(UUID userId, UUID familyId) {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();

        RefreshTokenEntity entity = new RefreshTokenEntity();
        entity.setId(UUID.randomUUID());
        entity.setUserId(userId);
        entity.setTokenHash(hash(raw));
        entity.setFamilyId(familyId);
        entity.setExpiresAt(now.plus(REFRESH_TOKEN_TTL));
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        repository.save(entity);
        return new Inserted(entity.getId(), raw);
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private record Inserted(UUID id, String rawToken) {}
}
