package com.nmin.Identity_service.infrastructure.persistence.repository;

import com.nmin.Identity_service.domain.role.Role;
import com.nmin.Identity_service.domain.role.repository.RoleRepository;
import com.nmin.Identity_service.infrastructure.persistence.entity.RoleEntity;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RoleRepositoryImpl implements RoleRepository {

    RoleJpaRepository jpaRepository;

    @Override
    public Optional<Role> findById(UUID roleId) {
        return jpaRepository.findActiveById(roleId).map(RoleRepositoryImpl::toDomain);
    }

    @Override
    public List<Role> findByNames(Collection<String> names) {
        if (names.isEmpty()) {
            return List.of();
        }
        return jpaRepository.findByNamesIn(names).stream().map(RoleRepositoryImpl::toDomain).toList();
    }

    @Override
    public List<Role> findAllActive(int page, int size) {
        return jpaRepository.findAllActive(PageRequest.of(page, size)).stream()
                .map(RoleRepositoryImpl::toDomain)
                .toList();
    }

    @Override
    public long countActive() {
        return jpaRepository.countActive();
    }

    private static Role toDomain(RoleEntity e) {
        return new Role(e.getRoleId(), e.getName(), e.getDescription(), Boolean.TRUE.equals(e.getIsSystem()));
    }
}
