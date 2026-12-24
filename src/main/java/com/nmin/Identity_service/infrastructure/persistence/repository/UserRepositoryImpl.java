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
import org.springframework.data.domain.Sort;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UserRepositoryImpl implements UserRepository {

    private static final Sort DEFAULT_USER_SORT = Sort.by(
            Sort.Order.desc("createdAt"),
            Sort.Order.asc("userId"));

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
        String cleanSearch = escapeLike(search);

        return jpaRepository.findAllWithFilters(
                        cleanStatus, cleanRole, cleanSearch, PageRequest.of(pageIndex, size, DEFAULT_USER_SORT))
                .stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public List<User> findAllUsersByOffset(long offset, int size, String statusFilter, String roleFilter, String search) {
        long safeOffset = Math.max(0L, offset);
        String cleanStatus = (statusFilter != null && !statusFilter.isBlank()) ? statusFilter.trim() : null;
        String cleanRole = (roleFilter != null && !roleFilter.isBlank()) ? roleFilter.trim() : null;
        String cleanSearch = escapeLike(search);

        return jpaRepository.findAllWithFilters(
                        cleanStatus, cleanRole, cleanSearch,
                        new OffsetBasedPageRequest(safeOffset, size, DEFAULT_USER_SORT))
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
        String cleanSearch = escapeLike(search);

        return jpaRepository.countWithFilters(cleanStatus, cleanRole, cleanSearch);
    }

    @Override
    public long countActiveAdmins() {
        return jpaRepository.countActiveAdmins();
    }

    @Override
    public long countActiveAdminsForUpdate() {
        // Lock first, then count in a new statement: after waiting for the lock, PostgreSQL
        // re-checks only the locked users row, so a role removed meanwhile would still be counted.
        jpaRepository.findActiveAdminsForUpdate();
        return jpaRepository.countActiveAdmins();
    }

    static String escapeLike(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        return search.trim()
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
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
     * Soft-delete: sets deleted_at = NOW() and scrubs personal data (email, username, full_name,
     * avatar_url, bio) while keeping the row and user_id intact.
     */
    @Override
    @Transactional
    public void delete(UUID userId) {
        String deletedEmail = "deleted-" + userId + "@deleted.invalid";
        String deletedUsername = "deleted_" + userId.toString().replace("-", "");
        jpaRepository.softDeleteAndScrub(userId, deletedEmail, deletedUsername, LocalDateTime.now());
    }
}