package com.nmin.Identity_service.application.auth.usecase;

import com.nmin.Identity_service.application.auth.command.RegisterCommand;
import com.nmin.Identity_service.application.auth.result.RegisterResult;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.PasswordPolicy;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.auth.exception.EmailAlreadyExistsException;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import com.nmin.Identity_service.application.auth.gateway.PasswordGateway;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RegisterUseCase {

    // Seeded USER role — see V20260703__init_schema.sql
    private static final UUID USER_ROLE_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern USERNAME_PATTERN =
            Pattern.compile("^[A-Za-z0-9_]{3,50}$");

    AuthRepository authRepository;
    UserRepository userRepository;
    PasswordGateway passwordGateway;

    @Transactional
    public RegisterResult execute(RegisterCommand command) {

        // 1. Validation & email normalisation
        validateInput(command);
        String email = command.email().trim().toLowerCase(Locale.ROOT);

        // 2. optimistic duplicate check before hashing; the DB unique index is the hard guard
        authRepository.findByEmail(email).ifPresent(existing -> {
            throw new EmailAlreadyExistsException();
        });

        // 3. Create Auth and save — a concurrent duplicate hits the DB unique index and the
        //    repository translates it into EmailAlreadyExistsException
        String passwordHash = passwordGateway.hash(command.password());

        // 4. use factory method to enforce domain invariants at construction
        Auth auth = Auth.create(
            email,
            passwordHash,
            "LOCAL",
            List.of(USER_ROLE_ID));
        Auth savedAuth = authRepository.save(auth);

        // 5. Create User and save
        User user = User.create(
                savedAuth.getAuthId(),
                email,
                command.username(),
                command.fullName()
        );
        User savedUser = userRepository.save(user);

        log.info("Registered new auth: {}", savedAuth.getAuthId());
        return toResult(savedAuth, savedUser);
    }

    private RegisterResult toResult(Auth auth, User user) {
        return new RegisterResult(
                auth.getAuthId(),
                auth.getEmail(),
                user.getUsername(),
                "Registration successful"
        );
    }

    private void validateInput(RegisterCommand command) {
        if (!org.springframework.util.StringUtils.hasText(command.email()) ||
                !org.springframework.util.StringUtils.hasText(command.password()) ||
                !org.springframework.util.StringUtils.hasText(command.username()) ||
                !org.springframework.util.StringUtils.hasText(command.fullName())) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED, "Missing required fields");
        }
        
        PasswordPolicy.requireStrong(command.password());
        if (!EMAIL_PATTERN.matcher(command.email().trim()).matches()) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED, "Email format is invalid");
        }
        if (isBlank(command.username())) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED, "Username is required");
        }
        if (!USERNAME_PATTERN.matcher(command.username()).matches()) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED,
                    "Username must be 3–50 characters and contain only letters, digits, or underscores");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
