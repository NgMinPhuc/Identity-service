package com.nmin.Identity_service.application.auth.usecase;

import com.nmin.Identity_service.application.auth.command.ChangePasswordCommand;
import com.nmin.Identity_service.domain.auth.Auth;
import com.nmin.Identity_service.domain.auth.PasswordPolicy;
import com.nmin.Identity_service.domain.auth.exception.AuthErrorCode;
import com.nmin.Identity_service.domain.auth.exception.AuthNotFoundException;
import com.nmin.Identity_service.domain.auth.exception.InvalidCredentialsException;
import com.nmin.Identity_service.domain.auth.exception.SamePasswordException;
import com.nmin.Identity_service.domain.auth.repository.AuthRepository;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.application.auth.gateway.PasswordGateway;
import com.nmin.Identity_service.application.auth.gateway.RefreshTokenGateway;
import com.nmin.Identity_service.application.auth.gateway.TokenVersionGateway;
import com.nmin.Identity_service.application.user.usecase.BasicUserProfileUseCase;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ChangePasswordUseCase {

    AuthRepository authRepository;
    PasswordGateway passwordGateway;
    BasicUserProfileUseCase basicUserProfileUseCase;
    RefreshTokenGateway refreshTokenGateway;
    TokenVersionGateway tokenVersionGateway;

    private void validateInput(ChangePasswordCommand command) {
        if (!org.springframework.util.StringUtils.hasText(command.oldPassword()) || 
            !org.springframework.util.StringUtils.hasText(command.newPassword())) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED, "Passwords cannot be blank");
        }
        
        PasswordPolicy.requireStrong(command.newPassword());
        
        if (command.oldPassword().equals(command.newPassword())) {
            throw new IdentityException(AuthErrorCode.VALIDATION_FAILED, "New password must differ from current");
        }
    }

    @Transactional
    public void execute(ChangePasswordCommand command) {
        validateInput(command);
        
        Auth auth = authRepository.findById(command.authId())
                .orElseThrow(AuthNotFoundException::new);

        if (!passwordGateway.matches(command.oldPassword(), auth.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }

        if (passwordGateway.matches(command.newPassword(), auth.getPasswordHash())) {
            throw new SamePasswordException(auth.getAuthId().toString());
        }

        String newHash = passwordGateway.hash(command.newPassword());
        authRepository.updatePasswordHash(auth.getAuthId(), newHash);
        
        UUID userId = basicUserProfileUseCase.execute(auth.getAuthId()).getUserId();
        tokenVersionGateway.increment(userId);
        refreshTokenGateway.revokeAll(userId);
    }
}
