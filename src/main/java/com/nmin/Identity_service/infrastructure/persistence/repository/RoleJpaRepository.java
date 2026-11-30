package com.nmin.Identity_service.infrastructure.persistence.repository;

import com.nmin.Identity_service.infrastructure.persistence.entity.RoleEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface RoleJpaRepository extends JpaRepository<RoleEntity, UUID> {

    @Query("SELECT r FROM RoleEntity r WHERE r.deletedAt IS NULL ORDER BY r.name")
    Page<RoleEntity> findAllActive(Pageable pageable);

    @Query("SELECT r FROM RoleEntity r WHERE r.roleId = :roleId AND r.deletedAt IS NULL")
    java.util.Optional<RoleEntity> findActiveById(@org.springframework.data.repository.query.Param("roleId") UUID roleId);

    @Query("SELECT COUNT(r) FROM RoleEntity r WHERE r.deletedAt IS NULL")
    long countActive();

    @Query("SELECT r FROM RoleEntity r WHERE r.name IN :names AND r.deletedAt IS NULL")
    java.util.List<RoleEntity> findByNamesIn(@org.springframework.data.repository.query.Param("names") java.util.Collection<String> names);
}
