package com.sevennstack.autostay.identity.domain.dto;

import java.time.Duration;

public record AuthenticationPolicy(int maxFailedAttempts, Duration lockDuration, Duration idleTimeout) {
    public AuthenticationPolicy {
        if (maxFailedAttempts < 1 || maxFailedAttempts > Short.MAX_VALUE
                || lockDuration == null || lockDuration.isNegative() || lockDuration.isZero()
                || idleTimeout == null || idleTimeout.isNegative() || idleTimeout.isZero()) {
            throw new IllegalArgumentException("Invalid authentication policy");
        }
    }
}
