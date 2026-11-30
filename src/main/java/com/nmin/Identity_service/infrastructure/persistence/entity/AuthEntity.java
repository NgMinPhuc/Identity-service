package com.nmin.Identity_service.infrastructure.persistence.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "auth")
@Getter
@Setter
@NoArgsConstructor
public class AuthEntity {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "auth_id", columnDefinition = "uuid", updatable = false, nullable = false)
    UUID authId;

    @Column(name = "provider", length = 50, nullable = false)
    String provider;

    @Column(name = "provider_id", length = 100)
    String providerId;

    @Column(name = "password_hash", length = 255)
    String passwordHash;

    @Column(name = "email", length = 100)
    String email;

    @Column(name = "email_verified", nullable = false)
    Boolean emailVerified;

    @Column(name = "last_login_at")
    LocalDateTime lastLoginAt;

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

    @OneToMany(mappedBy = "auth", fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    Set<AuthRoleEntity> authRoles = new HashSet<>();
}
