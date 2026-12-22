package com.nmin.Identity_service.infrastructure.persistence.repository;

import com.nmin.Identity_service.infrastructure.persistence.entity.UserEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserJpaRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByUserIdAndDeletedAtIsNull(UUID userId);

    Optional<UserEntity> findByAuthId(UUID authId);

    @Query("SELECT u FROM UserEntity u WHERE LOWER(u.email) = LOWER(:email)")
    Optional<UserEntity> findByEmail(@Param("email") String email);

    Optional<UserEntity> findByUsername(String username);

    Page<UserEntity> findAllByDeletedAtIsNull(Pageable pageable);

    long countByDeletedAtIsNull();

    @Modifying
    @Query("UPDATE UserEntity u SET u.deletedAt = :deletedAt WHERE u.userId = :userId AND u.deletedAt IS NULL")
    void updateDeletedAt(@Param("userId") UUID userId, @Param("deletedAt") java.time.LocalDateTime deletedAt);

    @Query("SELECT u FROM UserEntity u WHERE u.deletedAt IS NULL " +
           "AND (CAST(:status AS string) IS NULL OR u.status = CAST(:status AS string)) " +
           "AND (CAST(:role AS string) IS NULL OR u.role = CAST(:role AS string)) " +
           "AND (CAST(:search AS string) IS NULL OR LOWER(u.username) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) " +
           "     OR LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) " +
           "     OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')))")
    Page<UserEntity> findAllWithFilters(@Param("status") String status, @Param("role") String role,
                                        @Param("search") String search, Pageable pageable);

    @Query("SELECT COUNT(u) FROM UserEntity u WHERE u.deletedAt IS NULL " +
           "AND (CAST(:status AS string) IS NULL OR u.status = CAST(:status AS string)) " +
           "AND (CAST(:role AS string) IS NULL OR u.role = CAST(:role AS string)) " +
           "AND (CAST(:search AS string) IS NULL OR LOWER(u.username) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) " +
           "     OR LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) " +
           "     OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')))")
    long countWithFilters(@Param("status") String status, @Param("role") String role, @Param("search") String search);

    @Query("SELECT u.tokenVersion FROM UserEntity u WHERE u.userId = :userId")
    Optional<Long> findTokenVersion(@Param("userId") UUID userId);

    @Modifying(flushAutomatically = true)
    @Query("UPDATE UserEntity u SET u.tokenVersion = u.tokenVersion + 1 WHERE u.userId = :userId")
    int incrementTokenVersion(@Param("userId") UUID userId);
}
