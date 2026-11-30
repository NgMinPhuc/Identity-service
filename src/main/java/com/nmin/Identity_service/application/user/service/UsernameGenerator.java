package com.nmin.Identity_service.application.user.service;

import com.nmin.Identity_service.domain.user.repository.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Component;

import java.util.Locale;

/** Derives a unique, policy-compliant username from an email's local part. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UsernameGenerator {

    UserRepository userRepository;

    public String generateFromEmail(String email) {
        String local = email == null ? "user" : email.split("@", 2)[0];
        String sanitized = local.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        if (sanitized.length() < 3) {
            sanitized = (sanitized + "_user").substring(0, Math.max(3, Math.min(sanitized.length() + 5, 40)));
        }
        if (sanitized.length() > 40) {
            sanitized = sanitized.substring(0, 40);
        }
        String candidate = sanitized;
        int suffix = 1;
        while (userRepository.findByUsername(candidate).isPresent()) {
            candidate = sanitized + "_" + suffix++;
        }
        return candidate;
    }
}
