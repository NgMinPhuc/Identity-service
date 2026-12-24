package com.nmin.Identity_service.infrastructure.persistence.repository;

import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.infrastructure.persistence.mapper.AuthEntityMapper;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AuthRepositoryImpl implements AuthRepository {

    AuthJpaRepository jpaRepository;
    AuthEntityMapper mapper;

    @Override
    public Optional<Auth> findById(UUID authId) {
        return jpaRepository.findById(authId).map(mapper::toDomain);
    }

    @Override
    public Optional<Auth> findByEmail(String email) {
        return jpaRepository.findByEmail(email).map(mapper::toDomain);
    }

    // NOTE: safe for new entities only (auth.getAuthId() == null).
    // For updates, use dedicated methods (updateLastLoginAt) to avoid
    // orphanRemoval on the authRoles collection deleting existing role assignments.
    @Override
    public Auth save(Auth auth) {
        // flush inside the try so a unique-index violation surfaces here, not at commit time
        try {
            return mapper.toDomain(jpaRepository.saveAndFlush(mapper.toEntity(auth)));
        } catch (DataIntegrityViolationException e) {
            throw UniqueConstraintTranslator.translate(e);
        }
    }

    @Override
    public void updateDeletedAt(UUID authId, LocalDateTime deletedAt) {
        jpaRepository.updateDeletedAt(authId, deletedAt);
    }

    @Override
    public void updateAuthRole(UUID authId, UUID roleId) {
        jpaRepository.updateAuthRole(authId, roleId);
    }

    @Override
    @Transactional
    public void updateLastLoginAt(UUID authId, LocalDateTime lastLoginAt) {
        jpaRepository.updateLastLoginAt(authId, lastLoginAt);
    }

    /**
     * Soft-delete: sets deleted_at = NOW() on the auth record.
     * Never issues a hard DELETE — the row must remain for audit purposes
     * and to allow the email to be reused by a new account (unique index
     * filters on deleted_at IS NULL).
     */
    @Override
    @Transactional
    public void delete(UUID authId) {
        jpaRepository.updateDeletedAt(authId, LocalDateTime.now());
    }

    @Override
    public List<String> findRoleNamesByAuthId(UUID authId) {
        return jpaRepository.findRoleNamesByAuthId(authId);
    }

    @Override
    public Map<UUID, List<String>> findRoleNamesByAuthIds(Collection<UUID> authIds) {
        if (authIds == null || authIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, List<String>> result = new HashMap<>();
        for (Object[] row : jpaRepository.findRoleNamesByAuthIds(authIds)) {
            UUID authId = (UUID) row[0];
            String roleName = (String) row[1];
            result.computeIfAbsent(authId, k -> new ArrayList<>()).add(roleName);
        }
        return result;
    }

    @Override
    public List<String> findPermissionNamesByAuthId(UUID authId) {
        return jpaRepository.findPermissionNamesByAuthId(authId);
    }
}

