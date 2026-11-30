package com.nmin.Identity_service.application.auth.command;

/** {@code passwordHash} is an already-computed BCrypt hash; the raw password never reaches this service. */
public record BootstrapAdminCommand(String email, String passwordHash, String displayName) {

    @Override
    public String toString() {
        return "BootstrapAdminCommand[email=<masked>, passwordHash=<redacted>, displayName=" + displayName + "]";
    }
}
