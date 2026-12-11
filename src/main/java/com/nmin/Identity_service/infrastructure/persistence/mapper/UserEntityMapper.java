package com.nmin.Identity_service.infrastructure.persistence.mapper;

import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.infrastructure.persistence.entity.UserEntity;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class UserEntityMapper {

    public User toDomain(UserEntity entity) {
        User user = new User();
        user.setUserId(entity.getUserId());
        user.setAuthId(entity.getAuthId());
        user.setEmail(entity.getEmail());
        user.setUsername(entity.getUsername());
        user.setFullName(entity.getFullName());
        user.setAvatarUrl(entity.getAvatarUrl());
        user.setBio(entity.getBio());
        user.setRole(entity.getRole());
        user.setStatus(entity.getStatus());
        user.setVersion(entity.getVersion());
        user.setCreatedAt(entity.getCreatedAt());
        user.setUpdatedAt(entity.getUpdatedAt());
        user.setDeletedAt(entity.getDeletedAt());
        return user;
    }

    public UserEntity toEntity(User domain) {
        UUID userId = domain.getUserId() != null
                ? domain.getUserId()
                : UUID.randomUUID();

        UserEntity entity = new UserEntity();
        entity.setUserId(userId);
        updateEntity(domain, entity);
        return entity;
    }

    public void updateEntity(User domain, UserEntity entity) {
        entity.setAuthId(domain.getAuthId());
        entity.setEmail(domain.getEmail());
        entity.setUsername(domain.getUsername());
        entity.setFullName(domain.getFullName());
        entity.setAvatarUrl(domain.getAvatarUrl());
        entity.setBio(domain.getBio());
        entity.setRole(domain.getRole());
        entity.setStatus(domain.getStatus() != null ? domain.getStatus() : "ACTIVE");
    }
}