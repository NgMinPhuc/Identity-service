package com.nmin.Identity_service.domain.user;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.FieldDefaults;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.AccessLevel;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class User {

    private UUID userId;
    private UUID authId;
    private String email;
    private String username;
    private String fullName;
    private String avatarUrl;
    private String bio;
    private String role;
    private String status;
    private Long version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime deletedAt;

    public static User create(UUID authId, String email, String username, String fullName) {
        Objects.requireNonNull(authId, "authId must not be null");
        Objects.requireNonNull(email, "email must not be null");
        Objects.requireNonNull(username, "username must not be null");

        User user = new User();
        user.userId = UUID.randomUUID();
        user.authId = authId;
        user.email = email;
        user.username = username;
        user.fullName = fullName;
        user.status = "ACTIVE";
        return user;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public boolean isActive() {
        return "ACTIVE".equals(status);
    }

    public boolean isSuspended() {
        return "BANNED".equals(status) || "INACTIVE".equals(status);
    }

    public void updateRole(String newRole) {
        this.role = newRole;
        this.updatedAt = LocalDateTime.now();
    }

    public void applyProfileUpdate(String username, String fullName, String bio, String avatarUrl) {
        if (username  != null) this.username  = username;
        if (fullName  != null) this.fullName  = fullName;
        if (bio       != null) this.bio       = bio;
        if (avatarUrl != null) this.avatarUrl = avatarUrl;
    }
}