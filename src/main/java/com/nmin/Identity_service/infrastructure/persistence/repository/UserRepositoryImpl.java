package com.nmin.Identity_service.infrastructure.persistence.repository;

import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import com.nmin.Identity_service.infrastructure.persistence.mapper.UserEntityMapper;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UserRepositoryImpl implements UserRepository {

    UserJpaRepository jpaRepository;
    UserEntityMapper mapper;

    @Override
    public Optional<User> findById(UUID userId) {
        return jpaRepository.findByUserIdAndDeletedAtIsNull(userId).map(mapper::toDomain);
    }

    @Override
    public Optional<User> findByAuthId(UUID authId) {
        return jpaRepository.findByAuthId(authId).map(mapper::toDomain);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return jpaRepository.findByEmail(email).map(mapper::toDomain);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return jpaRepository.findByUsername(username).map(mapper::toDomain);
    }

    @Override
    public List<User> findAllUsers(int page, int size, String statusFilter, String search) {
        return findAllUsers(page, size, statusFilter, null, search);
    }

    @Override
    public List<User> findAllUsers(int page, int size, String statusFilter, String roleFilter, String search) {
        int pageIndex = Math.max(0, page);
        String cleanStatus = (statusFilter != null && !statusFilter.isBlank()) ? statusFilter.trim() : null;
        String cleanRole = (roleFilter != null && !roleFilter.isBlank()) ? roleFilter.trim() : null;
        String cleanSearch = (search != null && !search.isBlank()) ? search.trim() : null;

        return jpaRepository.findAllWithFilters(cleanStatus, cleanRole, cleanSearch, PageRequest.of(pageIndex, size))
                .stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public long countUsers(String statusFilter, String search) {
        return countUsers(statusFilter, null, search);
    }

    @Override
    public long countUsers(String statusFilter, String roleFilter, String search) {
        String cleanStatus = (statusFilter != null && !statusFilter.isBlank()) ? statusFilter.trim() : null;
        String cleanRole = (roleFilter != null && !roleFilter.isBlank()) ? roleFilter.trim() : null;
        String cleanSearch = (search != null && !search.isBlank()) ? search.trim() : null;

        return jpaRepository.countWithFilters(cleanStatus, cleanRole, cleanSearch);
    }

    @Override
    public User save(User user) {
        com.nmin.Identity_service.infrastructure.persistence.entity.UserEntity entity;
        if (user.getUserId() != null) {
            entity = jpaRepository.findById(user.getUserId())
                    .orElseGet(com.nmin.Identity_service.infrastructure.persistence.entity.UserEntity::new);
            if (entity.getUserId() == null) {
                entity.setUserId(user.getUserId());
            }
        } else {
            entity = new com.nmin.Identity_service.infrastructure.persistence.entity.UserEntity();
            entity.setUserId(UUID.randomUUID());
        }
        mapper.updateEntity(user, entity);
        // flush inside the try so a unique-index violation surfaces here, not at commit time
        try {
            return mapper.toDomain(jpaRepository.saveAndFlush(entity));
        } catch (DataIntegrityViolationException e) {
            throw UniqueConstraintTranslator.translate(e);
        }
    }

    /**
     * Soft-delete: sets deleted_at = NOW(). Never issues a hard DELETE.
     */
    @Override
    @Transactional
    public void delete(UUID userId) {
        jpaRepository.updateDeletedAt(userId, LocalDateTime.now());
    }
}