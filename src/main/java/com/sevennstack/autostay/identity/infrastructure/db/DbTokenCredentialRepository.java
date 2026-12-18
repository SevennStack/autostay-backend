package com.sevennstack.autostay.identity.infrastructure.db;

import com.sevennstack.autostay.identity.domain.repository.TokenCredentialRepository;
import com.sevennstack.autostay.identity.domain.entity.TokenCredential;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DbTokenCredentialRepository implements TokenCredentialRepository {
    private static final RowMapper<TokenCredential> MAPPER = (row, number) -> {
        Timestamp revokedAt = row.getTimestamp("revoked_at");
        return new TokenCredential(row.getLong("id"), row.getInt("user_id"),
                row.getString("token_hash"), row.getTimestamp("issued_at").toInstant(),
                row.getTimestamp("last_activity_at").toInstant(),
                row.getTimestamp("expires_at").toInstant(),
                revokedAt == null ? null : revokedAt.toInstant());
    };
    private final JdbcTemplate jdbc;

    public DbTokenCredentialRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void create(int userId, String tokenHash, Instant issuedAt, Instant expiresAt) {
        jdbc.update("""
                INSERT INTO token_credential (user_id, token_hash, issued_at, last_activity_at, expires_at)
                VALUES (?, ?, ?, ?, ?)
                """, userId, tokenHash, Timestamp.from(issuedAt), Timestamp.from(issuedAt), Timestamp.from(expiresAt));
    }

    @Override
    public Optional<TokenCredential> findByHash(String tokenHash) {
        return jdbc.query("SELECT * FROM token_credential WHERE token_hash = ?", MAPPER, tokenHash)
                .stream().findFirst();
    }

    @Override
    public Optional<TokenCredential> findByHashForUpdate(String tokenHash) {
        return jdbc.query("SELECT * FROM token_credential WHERE token_hash = ? FOR UPDATE", MAPPER, tokenHash)
                .stream().findFirst();
    }

    @Override
    public void updateActivity(long id, Instant now, Instant expiresAt) {
        jdbc.update("UPDATE token_credential SET last_activity_at = ?, expires_at = ? WHERE id = ?",
                Timestamp.from(now), Timestamp.from(expiresAt), id);
    }

    @Override
    public void revoke(String tokenHash, Instant now) {
        jdbc.update("UPDATE token_credential SET revoked_at = ? WHERE token_hash = ? AND revoked_at IS NULL",
                Timestamp.from(now), tokenHash);
    }

    @Override
    public void revokeAllForUser(int userId, Instant now) {
        jdbc.update("UPDATE token_credential SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL",
                Timestamp.from(now), userId);
    }

    @Override
    public void revokeOtherForUser(int userId, long preservedCredentialId, Instant now) {
        jdbc.update("UPDATE token_credential SET revoked_at = ? WHERE user_id = ? AND id <> ? AND revoked_at IS NULL",
                Timestamp.from(now), userId, preservedCredentialId);
    }
}
