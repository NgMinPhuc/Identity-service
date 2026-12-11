package com.nmin.Identity_service.infrastructure.config;

import com.nmin.Identity_service.application.auth.command.BootstrapAdminCommand;
import com.nmin.Identity_service.application.auth.usecase.BootstrapAdminUseCase;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;

/** Runs after the context (and so Flyway) is ready, in every profile. Bad configuration stops the start. */
@Slf4j
@Component
@RequiredArgsConstructor
@EnableConfigurationProperties(AdminBootstrapProperties.class)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final String DEFAULT_DISPLAY_NAME = "Admin";
    // Spring's BCryptPasswordEncoder accepts $2a, $2b and $2y; the body is 22 salt + 31 hash chars.
    static final Pattern BCRYPT_PATTERN = Pattern.compile("^\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}$");

    AdminBootstrapProperties properties;
    BootstrapAdminUseCase bootstrapAdminUseCase;

    @Override
    public void run(ApplicationArguments args) {
        boolean hasEmail = StringUtils.hasText(properties.getEmail());
        boolean hasHash = StringUtils.hasText(properties.getPasswordHash());
        if (!hasEmail && !hasHash) {
            log.info("Admin bootstrap skipped: ADMIN_BOOTSTRAP_EMAIL and ADMIN_BOOTSTRAP_PASSWORD_HASH are not set");
            return;
        }
        if (hasEmail != hasHash) {
            throw new IllegalStateException(
                    "ADMIN_BOOTSTRAP_EMAIL and ADMIN_BOOTSTRAP_PASSWORD_HASH must be set together or both left empty");
        }
        String hash = properties.getPasswordHash().trim();
        if (!BCRYPT_PATTERN.matcher(hash).matches()) {
            // never echo the value: a mistyped raw password would end up in the logs
            throw new IllegalStateException(
                    "ADMIN_BOOTSTRAP_PASSWORD_HASH is not a BCrypt hash ($2a$/$2b$/$2y$); generate one with scripts/hash-secret.sh");
        }
        String displayName = StringUtils.hasText(properties.getDisplayName())
                ? properties.getDisplayName().trim()
                : DEFAULT_DISPLAY_NAME;
        bootstrapAdminUseCase.execute(new BootstrapAdminCommand(properties.getEmail().trim(), hash, displayName));
    }
}
