package com.nmin.Identity_service.application.user.command;

import java.util.UUID;

/** Authenticated principal of the current RPC, resolved by the delivery layer from the verified JWT. */
public record Caller(UUID userId, boolean admin) {

    public static Caller user(UUID userId) {
        return new Caller(userId, false);
    }

    public static Caller admin(UUID userId) {
        return new Caller(userId, true);
    }
}
