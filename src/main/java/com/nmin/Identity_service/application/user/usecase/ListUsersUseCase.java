package com.nmin.Identity_service.application.user.usecase;

import com.nmin.Identity_service.application.user.command.ListUsersCommand;
import com.nmin.Identity_service.application.user.result.ListUsersResult;
import com.nmin.Identity_service.application.user.result.UserSummary;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.UserDomainException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ListUsersUseCase {

    private static final int MAX_PAGE_SIZE = 100;

    UserRepository userRepository;
    AuthRepository authRepository;

    @Transactional(readOnly = true)
    public ListUsersResult execute(ListUsersCommand command) {
        if (command.offset() != null && command.offset() < 0) {
            throw new UserDomainException(UserErrorCode.INVALID_PAGE_NUMBER, "offset=" + command.offset());
        }
        if (command.page() < 0) {
            throw new UserDomainException(UserErrorCode.INVALID_PAGE_NUMBER, "page=" + command.page());
        }
        if (command.size() <= 0 || command.size() > MAX_PAGE_SIZE) {
            throw new UserDomainException(UserErrorCode.INVALID_PAGE_SIZE, "size=" + command.size());
        }

        List<User> users;
        if (command.offset() != null) {
            users = userRepository.findAllUsersByOffset(
                    command.offset(), command.size(), command.statusFilter(), command.roleFilter(), command.search());
        } else {
            users = command.roleFilter() == null
                    ? userRepository.findAllUsers(command.page(), command.size(), command.statusFilter(), command.search())
                    : userRepository.findAllUsers(
                            command.page(), command.size(), command.statusFilter(), command.roleFilter(), command.search());
        }
        long total = command.roleFilter() == null
                ? userRepository.countUsers(command.statusFilter(), command.search())
                : userRepository.countUsers(command.statusFilter(), command.roleFilter(), command.search());

        List<UUID> authIds = users.stream()
                .map(User::getAuthId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<UUID, List<String>> rolesByAuthId = authIds.isEmpty()
                ? Map.of()
                : authRepository.findRoleNamesByAuthIds(authIds);

        List<UserSummary> summaries = users.stream()
                .map(u -> new UserSummary(
                        u.getUserId(),
                        u.getUsername(),
                        u.getEmail(),
                        u.getFullName(),
                        u.getStatus(),
                        rolesByAuthId.getOrDefault(u.getAuthId(), List.of()),
                        u.getCreatedAt()
                ))
                .toList();

        log.info("ListUsers page={} size={} statusFilter={} hasSearch={} returned={} total={}",
                command.page(), command.size(), command.statusFilter(), command.search() != null, summaries.size(), total);
        return new ListUsersResult(summaries, total);
    }
}
