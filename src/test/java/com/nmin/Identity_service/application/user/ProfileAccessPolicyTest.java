package com.nmin.Identity_service.application.user;

import com.nmin.Identity_service.application.user.command.Caller;
import com.nmin.Identity_service.application.user.policy.ProfileAccessPolicy;
import com.nmin.Identity_service.domain.auth.exception.InvalidTokenException;
import com.nmin.Identity_service.domain.exception.IdentityException;
import com.nmin.Identity_service.domain.user.exception.UserErrorCode;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProfileAccessPolicyTest {

    private final UUID callerId = UUID.randomUUID();
    private final UUID otherId = UUID.randomUUID();

    @Test
    void resolveTarget_withNullRequested_returnsCaller() {
        assertThat(ProfileAccessPolicy.resolveTarget(Caller.user(callerId), null)).isEqualTo(callerId);
    }

    @Test
    void resolveTarget_withOwnId_returnsCaller() {
        assertThat(ProfileAccessPolicy.resolveTarget(Caller.user(callerId), callerId)).isEqualTo(callerId);
    }

    @Test
    void resolveTarget_withOtherIdAsNonAdmin_throwsPermissionDenied() {
        assertThatThrownBy(() -> ProfileAccessPolicy.resolveTarget(Caller.user(callerId), otherId))
                .isInstanceOfSatisfying(IdentityException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.PERMISSION_DENIED));
    }

    @Test
    void resolveTarget_withOtherIdAsAdmin_returnsRequested() {
        assertThat(ProfileAccessPolicy.resolveTarget(Caller.admin(callerId), otherId)).isEqualTo(otherId);
    }

    @Test
    void resolveTarget_withoutCaller_throwsInvalidToken() {
        assertThatThrownBy(() -> ProfileAccessPolicy.resolveTarget(null, otherId))
                .isInstanceOf(InvalidTokenException.class);
        assertThatThrownBy(() -> ProfileAccessPolicy.resolveTarget(new Caller(null, true), otherId))
                .isInstanceOf(InvalidTokenException.class);
    }
}
