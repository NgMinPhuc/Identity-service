package com.nmin.Identity_service.infrastructure.persistence.repository;

import com.nmin.Identity_service.infrastructure.persistence.entity.PermissionEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface PermissionJpaRepository extends JpaRepository<PermissionEntity, UUID> {

    @Query("SELECT p FROM PermissionEntity p WHERE p.deletedAt IS NULL " +
           "AND (CAST(:resource AS string) IS NULL OR p.resource = CAST(:resource AS string)) " +
           "ORDER BY p.name")
    Page<PermissionEntity> findAllActive(@Param("resource") String resource, Pageable pageable);

    @Query("SELECT p FROM PermissionEntity p WHERE p.name IN :names AND p.deletedAt IS NULL")
    java.util.List<PermissionEntity> findByNamesIn(@Param("names") java.util.Collection<String> names);

    @Query("SELECT COUNT(p) FROM PermissionEntity p WHERE p.deletedAt IS NULL " +
           "AND (CAST(:resource AS string) IS NULL OR p.resource = CAST(:resource AS string))")
    long countActive(@Param("resource") String resource);
}
