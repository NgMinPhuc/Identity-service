package com.nmin.Identity_service.infrastructure.persistence.mapper;

import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.infrastructure.persistence.entity.AuthEntity;
import com.nmin.Identity_service.infrastructure.persistence.entity.AuthRoleEntity;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
public class AuthEntityMapper {

    public Auth toDomain(AuthEntity entity) {
        Auth auth = new Auth();
        auth.setAuthId(entity.getAuthId());
        auth.setProvider(entity.getProvider());
        auth.setProviderId(entity.getProviderId());
        auth.setPasswordHash(entity.getPasswordHash());
        auth.setEmail(entity.getEmail());
        auth.setEmailVerified(Boolean.TRUE.equals(entity.getEmailVerified()));
        auth.setLastLoginAt(entity.getLastLoginAt());
        auth.setVersion(entity.getVersion());
        auth.setCreatedAt(entity.getCreatedAt());
        auth.setUpdatedAt(entity.getUpdatedAt());
        auth.setDeletedAt(entity.getDeletedAt());

        List<UUID> roleIds = new ArrayList<>();
        if (entity.getAuthRoles() != null) {
            entity.getAuthRoles().forEach(ar -> roleIds.add(ar.getRoleId()));
        }
        auth.setRoleIds(roleIds);

        return auth;
    }

    public AuthEntity toEntity(Auth domain) {
        UUID authId = domain.getAuthId() != null
                ? domain.getAuthId()
                : UUID.randomUUID();

        AuthEntity entity = new AuthEntity();
        entity.setAuthId(authId);
        entity.setProvider(domain.getProvider());
        entity.setProviderId(domain.getProviderId());
        entity.setPasswordHash(domain.getPasswordHash());
        entity.setEmail(domain.getEmail());
        entity.setEmailVerified(domain.isEmailVerified());
        entity.setLastLoginAt(domain.getLastLoginAt());

        if (domain.getRoleIds() != null) {
            for (UUID roleId : domain.getRoleIds()) {
                AuthRoleEntity authRole = new AuthRoleEntity();
                authRole.setAuthId(authId);
                authRole.setRoleId(roleId);
                authRole.setAssignedAt(LocalDateTime.now());
                authRole.setAuth(entity);
                entity.getAuthRoles().add(authRole);
            }
        }

        return entity;
    }
}
