package com.nmin.Identity_service.infrastructure.persistence.repository;

import com.nmin.Identity_service.domain.permission.Permission;
import com.nmin.Identity_service.domain.permission.repository.PermissionRepository;
import com.nmin.Identity_service.infrastructure.persistence.entity.PermissionEntity;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PermissionRepositoryImpl implements PermissionRepository {

    PermissionJpaRepository jpaRepository;

    @Override
    public List<Permission> findByNames(Collection<String> names) {
        if (names.isEmpty()) {
            return List.of();
        }
        return jpaRepository.findByNamesIn(names).stream().map(PermissionRepositoryImpl::toDomain).toList();
    }

    @Override
    public List<Permission> findAllActive(String resource, int page, int size) {
        return jpaRepository.findAllActive(resource, PageRequest.of(page, size)).stream()
                .map(PermissionRepositoryImpl::toDomain)
                .toList();
    }

    @Override
    public long countActive(String resource) {
        return jpaRepository.countActive(resource);
    }

    private static Permission toDomain(PermissionEntity e) {
        return new Permission(e.getPermissionId(), e.getName(), e.getDescription(), e.getResource(), e.getAction());
    }
}
