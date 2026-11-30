package com.nmin.Identity_service.infrastructure.persistence.repository;

import com.nmin.Identity_service.infrastructure.persistence.entity.AuthEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AuthJpaRepository extends JpaRepository<AuthEntity, UUID> {

    // H7: filter out soft-deleted records so their email can be reused after account deletion
    @Query("SELECT e FROM AuthEntity e WHERE e.email = :email AND e.deletedAt IS NULL")
    Optional<AuthEntity> findByEmail(@Param("email") String email);

    @Query("SELECT e FROM AuthEntity e WHERE e.provider = :provider AND e.providerId = :providerId AND e.deletedAt IS NULL")
    Optional<AuthEntity> findByProviderAndProviderId(@Param("provider") String provider,
                                                     @Param("providerId") String providerId);

    // N2: lightweight update instead of full entity round-trip that would cascade-delete roles
    @Modifying
    @Query("UPDATE AuthEntity e SET e.lastLoginAt = :lastLoginAt WHERE e.authId = :authId")
    void updateLastLoginAt(@Param("authId") UUID authId, @Param("lastLoginAt") LocalDateTime lastLoginAt);

    @Modifying
    @Query("UPDATE AuthEntity a SET a.passwordHash = :passwordHash WHERE a.authId = :authId AND a.deletedAt IS NULL")
    void updatePasswordHash(@Param("authId") UUID authId, @Param("passwordHash") String passwordHash);

    @Modifying
    @Query("UPDATE AuthEntity a SET a.deletedAt = :deletedAt WHERE a.authId = :authId AND a.deletedAt IS NULL")
    void updateDeletedAt(@Param("authId") UUID authId, @Param("deletedAt") LocalDateTime deletedAt);

    @Modifying
    @Query(value = "DELETE FROM auth_role WHERE auth_id = :authId; INSERT INTO auth_role (auth_id, role_id, assigned_at, version, created_at, updated_at) VALUES (:authId, :roleId, CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", nativeQuery = true)
    void updateAuthRole(@Param("authId") UUID authId, @Param("roleId") UUID roleId);

    @Query(value = """
            SELECT r.name FROM role r
            JOIN auth_role ar ON ar.role_id = r.role_id
            WHERE ar.auth_id = :authId AND r.deleted_at IS NULL
            """, nativeQuery = true)
    List<String> findRoleNamesByAuthId(@Param("authId") UUID authId);

    @Query(value = """
            SELECT DISTINCT p.name FROM permission p
            JOIN role_permission rp ON rp.permission_id = p.permission_id
            JOIN auth_role ar ON ar.role_id = rp.role_id
            WHERE ar.auth_id = :authId AND p.deleted_at IS NULL
            """, nativeQuery = true)
    List<String> findPermissionNamesByAuthId(@Param("authId") UUID authId);
}

