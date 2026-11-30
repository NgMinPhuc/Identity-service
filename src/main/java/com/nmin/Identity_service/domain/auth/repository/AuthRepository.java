package com.nmin.Identity_service.domain.auth.repository;

import com.nmin.Identity_service.domain.auth.Auth;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuthRepository {

    Optional<Auth> findById(UUID authId);

    Optional<Auth> findByEmail(String email);

    Optional<Auth> findByProviderAndProviderId(String provider, String providerId);

    Auth save(Auth auth);

    void delete(UUID authId);

    void updateDeletedAt(UUID authId, LocalDateTime deletedAt);

    void updateAuthRole(UUID authId, UUID roleId);

    void updateLastLoginAt(UUID authId, LocalDateTime lastLoginAt);

    void updatePasswordHash(UUID authId, String newPasswordHash);

    List<String> findRoleNamesByAuthId(UUID authId);

    List<String> findPermissionNamesByAuthId(UUID authId);
}
