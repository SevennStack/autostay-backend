package com.sevennstack.autostay.identity.infrastructure.db;

import com.sevennstack.autostay.identity.domain.repository.UserRepository;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.identity.domain.entity.User;
import java.sql.Timestamp;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DbUserRepository implements UserRepository {
    private static final String SELECT = """
            SELECT u.id, u.username, u.password_hash, r.name AS role_name,
                   u.branch_id, u.active, u.failed_attempts, u.locked_until
            FROM user_account u JOIN role r ON r.id = u.role_id
            """;
    private static final RowMapper<User> MAPPER = (row, number) -> {
        Timestamp lockedUntil = row.getTimestamp("locked_until");
        return new User(row.getInt("id"), row.getString("username"),
                row.getString("password_hash"), Role.fromName(row.getString("role_name")),
                row.getObject("branch_id", Integer.class), row.getBoolean("active"),
                row.getInt("failed_attempts"), lockedUntil == null ? null : lockedUntil.toInstant());
    };
    private final JdbcTemplate jdbc;

    public DbUserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<User> findByUsernameForUpdate(String username) {
        return jdbc.query(SELECT + " WHERE u.username = ? FOR UPDATE OF u", MAPPER, username)
                .stream().findFirst();
    }

    @Override
    public Optional<User> findById(int id) {
        return jdbc.query(SELECT + " WHERE u.id = ?", MAPPER, id).stream().findFirst();
    }

    @Override
    public void saveLoginState(User account) {
        jdbc.update("""
                UPDATE user_account SET failed_attempts = ?, locked_until = ? WHERE id = ?
                """, account.getFailedAttempts(), account.getLockedUntil() == null ? null
                : Timestamp.from(account.getLockedUntil()), account.getId());
    }
}
