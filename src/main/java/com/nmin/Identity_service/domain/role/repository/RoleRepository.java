package com.nmin.Identity_service.domain.role.repository;

import com.nmin.Identity_service.domain.role.Role;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Read-only port; roles are seeded and managed outside this service's RPCs. Soft-deleted roles are never returned. */
public interface RoleRepository {

    Optional<Role> findById(UUID roleId);

    List<Role> findByNames(Collection<String> names);

    List<Role> findAllActive(int page, int size);

    long countActive();
}
