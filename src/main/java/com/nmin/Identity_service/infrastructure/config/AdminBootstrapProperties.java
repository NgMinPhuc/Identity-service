package com.nmin.Identity_service.infrastructure.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "admin-bootstrap")
public class AdminBootstrapProperties {

    /** Email of the first admin. Blank together with {@code passwordHash} disables the bootstrap. */
    private String email = "";

    /** BCrypt hash ({@code $2a$}, {@code $2b$} or {@code $2y$}); raw passwords are rejected. Never logged. */
    private String passwordHash = "";

    private String displayName = "Admin";

    @Override
    public String toString() {
        return "AdminBootstrapProperties[email=<masked>, passwordHash=<redacted>, displayName=" + displayName + "]";
    }
}
