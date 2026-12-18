package com.sevennstack.autostay.identity.infrastructure.db;

import com.sevennstack.autostay.identity.domain.repository.UserRepository;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.identity.domain.entity.User;
import com.sevennstack.autostay.identity.domain.dto.UserQuery;
import com.sevennstack.autostay.identity.domain.enums.UserSort;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import java.sql.Timestamp;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DbUserRepository implements UserRepository {
    private static final String SELECT = """
            SELECT u.id, u.full_name, u.username, u.password_hash, r.name AS role_name,
                   u.branch_id, u.staff_shift_id, u.active, u.failed_attempts, u.locked_until, u.created_at
            FROM user_account u JOIN role r ON r.id = u.role_id
            """;
    private static final RowMapper<User> MAPPER = (row, number) -> {
        Timestamp lockedUntil = row.getTimestamp("locked_until");
        return new User(row.getInt("id"), row.getString("full_name"), row.getString("username"),
                row.getString("password_hash"), Role.fromName(row.getString("role_name")),
                row.getObject("branch_id", Integer.class), row.getObject("staff_shift_id", Integer.class),
                row.getBoolean("active"),
                row.getInt("failed_attempts"), lockedUntil == null ? null : lockedUntil.toInstant(),
                row.getTimestamp("created_at").toInstant());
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
    public Optional<User> findByIdForUpdate(int id) {
        return jdbc.query(SELECT + " WHERE u.id = ? FOR UPDATE OF u", MAPPER, id).stream().findFirst();
    }

    @Override
    public PageResult<User> search(UserQuery query) {
        StringBuilder where = new StringBuilder(" WHERE TRUE");
        List<Object> parameters = new ArrayList<>();
        if (query.q() != null) {
            where.append(" AND (u.full_name ILIKE ? ESCAPE '!' OR u.username ILIKE ? ESCAPE '!')");
            String search = "%" + query.q().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            parameters.add(search);
            parameters.add(search);
        }
        if (query.username() != null) {
            where.append(" AND u.username = ?");
            parameters.add(query.username());
        }
        if (query.role() != null) {
            where.append(" AND r.name = ?");
            parameters.add(query.role().getName());
        }
        if (query.branchId() != null) {
            where.append(" AND u.branch_id = ?");
            parameters.add(query.branchId());
        }
        if (query.staffShiftId() != null) {
            where.append(" AND u.staff_shift_id = ?");
            parameters.add(query.staffShiftId());
        }
        if (query.active() != null) {
            where.append(" AND u.active = ?");
            parameters.add(query.active());
        }
        long total = jdbc.queryForObject("SELECT count(*) FROM user_account u JOIN role r ON r.id = u.role_id"
                + where, Long.class, parameters.toArray());
        String column = switch (query.sort()) {
            case ID -> "u.id";
            case FULL_NAME -> "u.full_name";
            case USERNAME -> "u.username";
            case ROLE -> "r.name";
            case BRANCH_ID -> "u.branch_id";
            case STAFF_SHIFT_ID -> "u.staff_shift_id";
            case ACTIVE -> "u.active";
            case CREATED_AT -> "u.created_at";
        };
        String direction = query.ascending() ? "ASC" : "DESC";
        String order = " ORDER BY " + column + " " + direction + " NULLS LAST"
                + (query.sort() == UserSort.ID
                        ? "" : ", u.id " + direction);
        parameters.add(query.size());
        parameters.add(query.offset());
        List<User> content = jdbc.query(SELECT + where + order + " LIMIT ? OFFSET ?", MAPPER, parameters.toArray());
        return new PageResult<>(content, query.page(), query.size(), total);
    }

    @Override
    public int create(User user) {
        try {
            return jdbc.queryForObject("""
                    INSERT INTO user_account (full_name, username, password_hash, role_id, branch_id, staff_shift_id,
                        active, created_at)
                    VALUES (?, ?, ?, (SELECT id FROM role WHERE name = ?), ?, ?, ?, ?) RETURNING id
                    """, Integer.class, user.getFullName(), user.getUsername(), user.getPasswordHash(),
                    user.getRole().getName(), user.getBranchId(), user.getStaffShiftId(), user.isActive(),
                    Timestamp.from(user.getCreatedAt()));
        } catch (DuplicateKeyException exception) {
            throw duplicate(exception);
        }
    }

    @Override
    public void saveProfile(User user) {
        try {
            jdbc.update("""
                    UPDATE user_account SET full_name = ?, username = ?, password_hash = ?,
                        role_id = (SELECT id FROM role WHERE name = ?), branch_id = ?, staff_shift_id = ?, active = ?,
                        failed_attempts = ?, locked_until = ? WHERE id = ?
                    """, user.getFullName(), user.getUsername(), user.getPasswordHash(), user.getRole().getName(),
                    user.getBranchId(), user.getStaffShiftId(), user.isActive(), user.getFailedAttempts(),
                    user.getLockedUntil() == null ? null : Timestamp.from(user.getLockedUntil()), user.getId());
        } catch (DuplicateKeyException exception) {
            throw duplicate(exception);
        }
    }

    private ConflictException duplicate(DuplicateKeyException exception) {
        String message = exception.getMostSpecificCause().getMessage();
        if (message != null && message.contains("\"user_account_username_key\"")) {
            return new ConflictException("username_taken");
        }
        throw exception;
    }

    @Override
    public boolean staffShiftExists(int staffShiftId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM staff_shift WHERE id = ?)", Boolean.class, staffShiftId));
    }

    @Override
    public void saveLoginState(User account) {
        jdbc.update("""
                UPDATE user_account SET failed_attempts = ?, locked_until = ? WHERE id = ?
                """, account.getFailedAttempts(), account.getLockedUntil() == null ? null
                : Timestamp.from(account.getLockedUntil()), account.getId());
    }
}
