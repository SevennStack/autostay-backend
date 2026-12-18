package com.sevennstack.autostay.identity.domain.repository;

import com.sevennstack.autostay.identity.domain.entity.TokenCredential;
import java.time.Instant;
import java.util.Optional;

public interface TokenCredentialRepository {
    void create(int userId, String tokenHash, Instant issuedAt, Instant expiresAt);
    Optional<TokenCredential> findByHash(String tokenHash);
    Optional<TokenCredential> findByHashForUpdate(String tokenHash);
    void updateActivity(long id, Instant now, Instant expiresAt);
    void revoke(String tokenHash, Instant now);
    void revokeAllForUser(int userId, Instant now);
    void revokeOtherForUser(int userId, long preservedCredentialId, Instant now);
}
