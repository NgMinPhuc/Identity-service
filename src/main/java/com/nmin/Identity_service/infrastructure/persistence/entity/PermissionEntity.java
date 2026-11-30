package com.nmin.Identity_service.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "permission")
@Getter
@Setter
@NoArgsConstructor
public class PermissionEntity {
    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "permission_id", columnDefinition = "uuid")
    private UUID permissionId;

    @Column(name = "name", length = 50)
    private String name;

    @Column(name = "description")
    private String description;

    @Column(name = "resource", length = 100)
    private String resource;

    @Column(name = "action", length = 100)
    private String action;

    @jakarta.persistence.Version
    @Column(name = "version")
    private Long version;

    @org.hibernate.annotations.CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @org.hibernate.annotations.UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;
}

