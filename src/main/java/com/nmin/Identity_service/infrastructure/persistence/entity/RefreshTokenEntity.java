package com.nmin.Identity_service.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/** One row per issued refresh token; {@code tokenHash} is the SHA-256 hex of the opaque token. */
@Entity
@Table(name = "refresh_tokens")
@Getter
@Setter
@NoArgsConstructor
public class RefreshTokenEntity {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "id", columnDefinition = "uuid", updatable = false, nullable = false)
    UUID id;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", columnDefinition = "uuid", nullable = false, updatable = false)
    UUID userId;

    @Column(name = "token_hash", length = 64, nullable = false, unique = true, updatable = false)
    String tokenHash;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "family_id", columnDefinition = "uuid", nullable = false, updatable = false)
    UUID familyId;

    @Column(name = "expires_at", nullable = false, updatable = false)
    Instant expiresAt;

    @Column(name = "revoked_at")
    Instant revokedAt;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "replaced_by", columnDefinition = "uuid")
    UUID replacedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    Instant updatedAt;
}
