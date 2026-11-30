package com.nmin.Identity_service.application.user.usecase;

import com.nmin.Identity_service.application.auth.gateway.PasswordGateway;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.application.user.command.DeleteAccountCommand;
import com.nmin.Identity_service.application.user.gateway.UserPurgeGateway;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.auth.exception.AuthNotFoundException;
import com.nmin.Identity_service.domain.auth.exception.InvalidCredentialsException;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.User;
import com.nmin.Identity_service.domain.user.exception.UserNotFoundException;
import com.nmin.Identity_service.domain.user.repository.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.util.UUID;

/**
 * Deletes the caller's account after confirming their password.
 * Purges Interview and CV data first so that a downstream failure leaves the local account intact
 * and the caller can safely retry (downstream {@code PurgeUser} is idempotent).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DeleteAccountUseCase {

    UserRepository userRepository;
    AuthRepository authRepository;
    PasswordGateway passwordGateway;
    UserPurgeGateway userPurgeGateway;
    RefreshTokenGateway refreshTokenGateway;
    TokenVersionGateway tokenVersionGateway;
    TransactionOperations transactionOperations;

    public void execute(DeleteAccountCommand command) {
        if (command == null || command.userId() == null) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED, "User id is required");
        }
        if (command.password() == null || command.password().isBlank()) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED, "Password confirmation is required");
        }

        UUID userId = command.userId();
        UUID authId = transactionOperations.execute(status -> {
            status.setRollbackOnly();
            User user = userRepository.findById(userId)
                    .filter(u -> !u.isDeleted())
                    .orElseThrow(() -> new UserNotFoundException(userId.toString()));

            Auth auth = authRepository.findById(user.getAuthId())
                    .filter(a -> !a.isDeleted())
                    .orElseThrow(AuthNotFoundException::new);

            if (!passwordGateway.matches(command.password(), auth.getPasswordHash())) {
                throw new InvalidCredentialsException();
            }
            return auth.getAuthId();
        });

        // Purge downstream services before local deletion; if either fails, UNAVAILABLE is returned
        // and the local account remains intact for a safe retry.
        userPurgeGateway.purgeInterviewAndCv(userId);

        transactionOperations.executeWithoutResult(status -> {
            refreshTokenGateway.revokeAll(userId);
            tokenVersionGateway.increment(userId);
            userRepository.delete(userId);
            authRepository.delete(authId);
        });

        log.info("Account deleted and purged for userId: {}", userId);
    }
}
