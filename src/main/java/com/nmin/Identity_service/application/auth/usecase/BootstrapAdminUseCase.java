package com.nmin.Identity_service.application.auth.usecase;

import com.nmin.Identity_service.application.auth.command.BootstrapAdminCommand;
import com.nmin.Identity_service.application.auth.result.BootstrapAdminResult;
import com.nmin.Identity_service.application.user.service.UsernameGenerator;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.role.Role;
import com.nmin.Identity_service.domain.role.repository.RoleRepository;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.RoleNotFoundException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Creates the first ADMIN account (UC6/UC7 need one) and is safe to run on every start: it never changes an
 * existing account, so a pre-registered email cannot be turned into an admin through configuration.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class BootstrapAdminUseCase {

    static final String ADMIN_ROLE_NAME = "ADMIN";
    private static final String LOCAL_PROVIDER = "LOCAL";
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+(?:\\.[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+)*@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    AuthRepository authRepository;
    UserRepository userRepository;
    RoleRepository roleRepository;
    UsernameGenerator usernameGenerator;

    @Transactional
    public BootstrapAdminResult execute(BootstrapAdminCommand command) {
        String email = command.email() == null ? null : command.email().trim().toLowerCase(Locale.ROOT);
        if (email == null || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED, "Admin bootstrap email is invalid");
        }
        String maskedEmail = maskEmail(email);

        Optional<Auth> existing = authRepository.findByEmail(email);
        if (existing.isPresent()) {
            return handleExisting(existing.get(), maskedEmail);
        }

        Role adminRole = roleRepository.findByNames(List.of(ADMIN_ROLE_NAME)).stream()
                .findFirst()
                .orElseThrow(RoleNotFoundException::new);
        Auth auth = authRepository.save(
                Auth.create(email, command.passwordHash(), LOCAL_PROVIDER, List.of(adminRole.roleId())));
        userRepository.save(User.create(
                auth.getAuthId(),
                email,
                usernameGenerator.generateFromEmail(email),
                command.displayName()));
        log.info("Bootstrap admin created: email={}", maskedEmail);
        return BootstrapAdminResult.CREATED;
    }

    private BootstrapAdminResult handleExisting(Auth auth, String maskedEmail) {
        if (authRepository.findRoleNamesByAuthId(auth.getAuthId()).contains(ADMIN_ROLE_NAME)) {
            log.info("Bootstrap admin already exists: email={}", maskedEmail);
            return BootstrapAdminResult.ALREADY_ADMIN;
        }
        log.warn("Bootstrap skipped: email={} already belongs to a non-admin account; not promoting it", maskedEmail);
        return BootstrapAdminResult.EXISTING_NOT_PROMOTED;
    }

    /** {@code alice@example.com} -> {@code a***@example.com}. */
    public static String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
