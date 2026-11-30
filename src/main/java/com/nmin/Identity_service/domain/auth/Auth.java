package com.nmin.Identity_service.domain.auth;

import com.nmin.Identity_service.domain.auth.exception.SamePasswordException;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.FieldDefaults;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.AccessLevel;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class Auth {

    UUID authId;
    String provider;
    String providerId;
    String passwordHash;
    String email;
    boolean emailVerified;
    LocalDateTime lastLoginAt;
    Long version;
    LocalDateTime createdAt;
    LocalDateTime updatedAt;
    LocalDateTime deletedAt;
    List<UUID> roleIds = new ArrayList<>();

    public static Auth create(String email, String passwordHash, String provider, List<UUID> roleIds) {
        Objects.requireNonNull(email, "email must not be null");
        Objects.requireNonNull(passwordHash, "passwordHash must not be null");
        Objects.requireNonNull(provider, "provider must not be null");
        Auth auth = new Auth();
        auth.email = email;
        auth.passwordHash = passwordHash;
        auth.provider = provider;
        auth.emailVerified = false;
        auth.roleIds = new ArrayList<>(roleIds);
        return auth;
    }

    public void changePassword(String newPasswordHash) {
        if (this.passwordHash.equals(newPasswordHash)) {
            throw new SamePasswordException(this.authId.toString());
        }
        this.passwordHash = newPasswordHash;
        this.updatedAt = LocalDateTime.now();
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }
}
