package com.nmin.Identity_service.application.user.usecase;

import com.nmin.Identity_service.application.user.command.ListPermissionsCommand;
import com.nmin.Identity_service.application.user.result.ListPermissionsResult;
import com.nmin.Identity_service.application.user.result.PermissionSummary;
import com.nmin.Identity_service.domain.permission.repository.PermissionRepository;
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
public class ListPermissionsUseCase {

    PermissionRepository permissionRepository;

    @Transactional(readOnly = true)
    public ListPermissionsResult execute(ListPermissionsCommand command) {
        PageRules.validate(command.page(), command.size());

        String resource = (command.resourceFilter() != null && !command.resourceFilter().isBlank())
                ? command.resourceFilter().trim()
                : null;

        List<PermissionSummary> summaries = permissionRepository
                .findAllActive(resource, command.page(), command.size()).stream()
                .map(p -> new PermissionSummary(p.permissionId(), p.name(), p.description(), p.resource(), p.action()))
                .toList();

        long total = permissionRepository.countActive(resource);
        log.info("ListPermissions page={} size={} resource={} returned={} total={}",
                command.page(), command.size(), resource, summaries.size(), total);
        return new ListPermissionsResult(summaries, total);
    }
}
