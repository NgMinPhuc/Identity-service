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

    long countUsers(String statusFilter, String search);

    void delete(UUID userId);
}