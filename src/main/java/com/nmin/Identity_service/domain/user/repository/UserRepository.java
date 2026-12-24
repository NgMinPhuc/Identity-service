package com.nmin.Identity_service.domain.user.repository;

import com.nmin.Identity_service.domain.user.User;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository {

    Optional<User> findById(UUID userId);

    Optional<User> findByAuthId(UUID authId);

    Optional<User> findByEmail(String email);

    Optional<User> findByUsername(String username);

    User save(User user);

    List<User> findAllUsers(int page, int size, String statusFilter, String search);

    default List<User> findAllUsers(int page, int size, String statusFilter, String roleFilter, String search) {
        return findAllUsers(page, size, statusFilter, search);
    }

    default List<User> findAllUsersByOffset(long offset, int size, String statusFilter, String roleFilter, String search) {
        int page = size > 0 ? (int) (offset / size) : 0;
        return findAllUsers(page, size, statusFilter, roleFilter, search);
    }

    long countUsers(String statusFilter, String search);

    default long countUsers(String statusFilter, String roleFilter, String search) {
        return countUsers(statusFilter, search);
    }

    default long countActiveAdmins() {
        return 0L;
    }

    default long countActiveAdminsForUpdate() {
        return countActiveAdmins();
    }

    void delete(UUID userId);
}