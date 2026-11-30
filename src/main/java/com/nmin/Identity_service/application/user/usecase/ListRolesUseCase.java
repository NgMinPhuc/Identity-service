package com.nmin.Identity_service.application.user.usecase;

import com.nmin.Identity_service.application.user.command.ListRolesCommand;
import com.nmin.Identity_service.application.user.result.ListRolesResult;
import com.nmin.Identity_service.application.user.result.RoleSummary;
import com.nmin.Identity_service.domain.role.repository.RoleRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ListRolesUseCase {

    RoleRepository roleRepository;

    @Transactional(readOnly = true)
    public ListRolesResult execute(ListRolesCommand command) {
        PageRules.validate(command.page(), command.size());

        List<RoleSummary> summaries = roleRepository.findAllActive(command.page(), command.size()).stream()
                .map(r -> new RoleSummary(r.roleId(), r.name(), r.description(), r.isSystem()))
                .toList();

        long total = roleRepository.countActive();
        log.info("ListRoles page={} size={} returned={} total={}", command.page(), command.size(),
                summaries.size(), total);
        return new ListRolesResult(summaries, total);
    }
}
