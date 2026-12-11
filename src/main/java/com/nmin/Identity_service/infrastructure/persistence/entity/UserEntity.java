package com.nmin.Identity_service.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// DynamicUpdate: token_version is bumped by a JPQL UPDATE; a full-row UPDATE from a stale entity must not undo it.
@Entity
@DynamicUpdate
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class UserEntity {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", columnDefinition = "uuid", updatable = false, nullable = false)
    UUID userId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "auth_id", columnDefinition = "uuid", nullable = false, unique = true)
    UUID authId;

    @Column(name = "email", length = 100, nullable = false, unique = true)
    String email;

    @Column(name = "username", length = 50, nullable = false, unique = true)
    String username;

    @Column(name = "full_name", length = 255)
    String fullName;

    @Column(name = "avatar_url", length = 500)
    String avatarUrl;

    @Column(name = "bio", columnDefinition = "TEXT")
    String bio;

    @Column(name = "role", length = 50)
    String role;

    @Column(name = "status", length = 20, nullable = false)
    String status;

    @Column(name = "token_version", nullable = false)
    long tokenVersion = 0L;

    @Version
    @Column(name = "version", nullable = false)
    Long version;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false, nullable = false)
    LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    LocalDateTime updatedAt;

    @Column(name = "deleted_at")
    LocalDateTime deletedAt;
}