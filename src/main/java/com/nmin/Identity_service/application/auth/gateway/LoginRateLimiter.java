package com.nmin.Identity_service.application.auth.gateway;

public interface LoginRateLimiter {

    /** Consumes one attempt for the key; false when the key has used up its allowance. */
    boolean tryAcquire(String key);
}
