package com.nmin.Identity_service.domain.permission.repository;

import com.nmin.Identity_service.domain.permission.Permission;

import java.util.Collection;
import java.util.List;

/** Read-only port. Soft-deleted permissions are never returned. */
public interface PermissionRepository {

    List<Permission> findByNames(Collection<String> names);

    /** @param resource exact-match filter, {@code null} for all resources */
    List<Permission> findAllActive(String resource, int page, int size);

    long countActive(String resource);
}
