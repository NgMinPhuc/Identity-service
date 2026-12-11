package com.nmin.Identity_service.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "auth_role")
@Getter
@Setter
@NoArgsConstructor
@IdClass(AuthRoleEntity.AuthRoleId.class)
public class AuthRoleEntity {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "auth_id", columnDefinition = "uuid", updatable = false, nullable = false)
    UUID authId;

    // role_id is stored as a plain UUID column. Roles are resolved via native queries
    // in AuthJpaRepository (findRoleNamesByAuthId / findPermissionNamesByAuthId).
    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "role_id", columnDefinition = "uuid", updatable = false, nullable = false)
    UUID roleId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "auth_id", insertable = false, updatable = false)
    AuthEntity auth;

    @Column(name = "assigned_at")
    LocalDateTime assignedAt;

    @Version
    @Column(name = "version", nullable = false)
    Long version;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false, nullable = false)
    LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    LocalDateTime updatedAt;

    @EqualsAndHashCode
    public static class AuthRoleId implements Serializable {
        UUID authId;
        UUID roleId;

        public AuthRoleId() {}

        public AuthRoleId(UUID authId, UUID roleId) {
            this.authId = authId;
            this.roleId = roleId;
        }
    }
}
