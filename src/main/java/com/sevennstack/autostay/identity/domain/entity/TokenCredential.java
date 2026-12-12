package com.sevennstack.autostay.identity.domain.entity;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@AllArgsConstructor
public class TokenCredential {
    private long id;
    private int userId;
    private String tokenHash;
    private Instant issuedAt;
    private Instant lastActivityAt;
    private Instant expiresAt;
    private Instant revokedAt;

    public boolean isValidAt(Instant now) {
        return revokedAt == null && !now.isBefore(issuedAt) && now.isBefore(expiresAt);
    }
}
