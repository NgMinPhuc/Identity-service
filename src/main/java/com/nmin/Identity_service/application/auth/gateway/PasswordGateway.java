package com.nmin.Identity_service.application.auth.gateway;

public interface PasswordGateway {
    String hash(String rawPassword);
    boolean matches(String rawPassword, String passwordHash);
}
