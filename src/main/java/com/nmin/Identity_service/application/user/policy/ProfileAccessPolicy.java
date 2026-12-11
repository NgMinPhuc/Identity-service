package com.nmin.Identity_service.application.user.policy;

import com.nmin.Identity_service.application.user.command.Caller;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;

import java.util.UUID;

/** Object-level authorization (anti-IDOR) for profile RPCs: users touch only their own profile; admins any. */
public final class ProfileAccessPolicy {

    private ProfileAccessPolicy() {
    }

    /**
     * @param requestedUserId target user, {@code null} means "the caller"
     * @return the user id the operation is allowed to act on
     * @throws InvalidTokenException when there is no authenticated caller
     * @throws IdentityException     {@link UserErrorCode#PERMISSION_DENIED} when a non-admin targets another user
     */
    public static UUID resolveTarget(Caller caller, UUID requestedUserId) {
        if (caller == null || caller.userId() == null) {
            throw new InvalidTokenException("Authentication is required");
        }
        if (requestedUserId == null || requestedUserId.equals(caller.userId())) {
            return caller.userId();
        }
        if (!caller.admin()) {
            throw new IdentityException(UserErrorCode.PERMISSION_DENIED, "Access denied to requested user profile");
        }
        return requestedUserId;
    }
}
