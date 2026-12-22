package com.nmin.Identity_service.application.auth.usecase;

import com.nmin.Identity_service.application.auth.command.LoginCommand;
import com.nmin.Identity_service.application.auth.result.LoginResult;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.exception.AccountSuspendedException;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.auth.exception.InvalidCredentialsException;
import com.nmin.Identity_service.domain.auth.exception.RateLimitExceededException;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import com.nmin.Identity_service.application.auth.gateway.LoginRateLimiter;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.application.auth.gateway.PasswordGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenGateway;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LoginUseCase {

    private static final String RATE_LIMIT_KEY_PREFIX = "rate:login:";

    // bcrypt (cost 12, same as BcryptPasswordService) of a random value nobody knows. Checked when the
    // email is unknown so that response time does not reveal whether an account exists.
    private static final String DUMMY_PASSWORD_HASH = "$2a$12$LiH3b6JM7ISeLdSVUrYa2e5WL8/JKEc7eD.oJDRGXIhqMfWet9bb.";

    AuthRepository authRepository;
    UserRepository userRepository;
    PasswordGateway passwordGateway;
    TokenGateway tokenGateway;
    RefreshTokenGateway refreshTokenGateway;
    TokenVersionGateway tokenVersionGateway;
    LoginRateLimiter loginRateLimiter;

    @Transactional
    public LoginResult execute(LoginCommand command) {

        // 1. Validate input & normalise email
        validateInput(command);
        String email = command.email().trim().toLowerCase(Locale.ROOT);

        // 2. rate limit before credential check to prevent brute-force
        enforceRateLimit(email);

        // 3. Authenticate
        Auth auth = authenticate(email, command.password());

        // 4. Load user and verify account is active
        User user = userRepository.findByAuthId(auth.getAuthId())
                .orElseThrow(UserNotFoundException::new);

        // 5. suspended/inactive users must not receive tokens; reported only after the password
        //    was proven correct, so the status of an account is not revealed to anyone else
        if (!user.isActive()) {
            log.warn("Login blocked for inactive authId: {}", auth.getAuthId());
            throw new AccountSuspendedException();
        }

        // 6. DB writes share one transaction with the refresh-token insert below
        authRepository.updateLastLoginAt(auth.getAuthId(), LocalDateTime.now());

        // 7. Generate tokens
        List<String> roles       = authRepository.findRoleNamesByAuthId(auth.getAuthId());
        List<String> permissions = authRepository.findPermissionNamesByAuthId(auth.getAuthId());
        long tokenVersion        = tokenVersionGateway.current(user.getUserId());

        // 8. pass username so the JWT includes the claim required by the payload contract
        String accessToken  = tokenGateway.generateAccessToken(
                auth, user.getUserId(), user.getUsername(), roles, permissions, tokenVersion);
        // 9. opaque refresh token; only its hash is persisted
        String refreshToken = refreshTokenGateway.issue(user.getUserId());

        log.info("Login successful for auth: {}", auth.getAuthId());
        return buildLoginResult(auth, user, accessToken, refreshToken);
    }

    private void enforceRateLimit(String email) {
        // email is already normalised so "A@x.com", " a@x.com " and "a@x.com" share one counter
        String key = RATE_LIMIT_KEY_PREFIX + email;
        if (!loginRateLimiter.tryAcquire(key)) {
            log.warn("Login rate limit exceeded");
            throw new RateLimitExceededException();
        }
    }

    private Auth authenticate(String email, String password) {
        Auth auth = authRepository.findByEmail(email).orElse(null);
        if (auth == null) {
            passwordGateway.matches(password, DUMMY_PASSWORD_HASH);
            throw new InvalidCredentialsException();
        }
        if (!passwordGateway.matches(password, auth.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        return auth;
    }

    private LoginResult buildLoginResult(Auth auth, User user, String accessToken, String refreshToken) {
        return new LoginResult(
                accessToken,
                refreshToken,
                TokenGateway.ACCESS_TOKEN_TTL_SECONDS,
                "Bearer",
                user.getUserId(),
                user.getUsername(),
                user.getAvatarUrl());
    }

    private void validateInput(LoginCommand command) {
        if (isBlank(command.email())) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED, "Email is required");
        }
        if (isBlank(command.password())) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED, "Password is required");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
