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
            SELECT u.id_usuario, u.username, u.password, r.nombre AS role_name,
                   u.id_sucursal, u.estado, u.intentos_fallidos, u.bloqueado_hasta
            FROM usuario u JOIN rol r ON r.id_rol = u.id_rol
            """;
    private static final RowMapper<User> MAPPER = (row, number) -> {
        Timestamp lockedUntil = row.getTimestamp("bloqueado_hasta");
        return new User(row.getInt("id_usuario"), row.getString("username"),
                row.getString("password"), Role.valueOf(row.getString("role_name")),
                row.getObject("id_sucursal", Integer.class), row.getBoolean("estado"),
                row.getInt("intentos_fallidos"), lockedUntil == null ? null : lockedUntil.toInstant());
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
        return jdbc.query(SELECT + " WHERE u.id_usuario = ?", MAPPER, id).stream().findFirst();
    }

    @Override
    public void saveLoginState(User account) {
        jdbc.update("""
                UPDATE usuario SET intentos_fallidos = ?, bloqueado_hasta = ? WHERE id_usuario = ?
                """, account.getFailedAttempts(), account.getLockedUntil() == null ? null
                : Timestamp.from(account.getLockedUntil()), account.getId());
    }
}
