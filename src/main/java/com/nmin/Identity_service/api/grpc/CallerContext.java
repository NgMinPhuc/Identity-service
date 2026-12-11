package com.nmin.Identity_service.api.grpc;

import com.nmin.Identity_service.application.user.command.Caller;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

/** Reads the authenticated caller that {@code JwtAuthInterceptor} placed in the security context. */
public final class CallerContext {

    private static final String ADMIN_AUTHORITY = "ROLE_ADMIN";

    private CallerContext() {
    }

    /** @throws InvalidTokenException when the call is anonymous or the principal is not a user id */
    public static Caller current() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            throw new InvalidTokenException("Authentication is required");
        }
        UUID userId;
        try {
            userId = UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException e) {
            throw new InvalidTokenException("Authentication is required");
        }
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(a -> ADMIN_AUTHORITY.equals(a.getAuthority()));
        return new Caller(userId, admin);
    }
}
