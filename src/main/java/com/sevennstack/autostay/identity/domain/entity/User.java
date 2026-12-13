package com.sevennstack.autostay.identity.domain.entity;

import com.sevennstack.autostay.identity.domain.dto.AuthenticationPolicy;
import com.sevennstack.autostay.shared.domain.enums.Role;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@AllArgsConstructor
public class User {
    private int id;
    private String username;
    private String passwordHash;
    private Role role;
    private Integer branchId;
    private boolean active;
    private int failedAttempts;
    private Instant lockedUntil;

    public boolean isLockedAt(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    public void recordFailure(Instant now, AuthenticationPolicy policy) {
        failedAttempts = lockedUntil != null && !isLockedAt(now) ? 1 : failedAttempts + 1;
        lockedUntil = failedAttempts >= policy.maxFailedAttempts() ? now.plus(policy.lockDuration()) : null;
    }

    public void resetFailures() {
        failedAttempts = 0;
        lockedUntil = null;
    }
}
