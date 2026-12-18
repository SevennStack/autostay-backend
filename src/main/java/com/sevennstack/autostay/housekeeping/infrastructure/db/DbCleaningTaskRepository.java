package com.sevennstack.autostay.housekeeping.infrastructure.db;

import com.sevennstack.autostay.housekeeping.domain.dto.CleaningTaskDetails;
import com.sevennstack.autostay.housekeeping.domain.dto.CleaningTaskQuery;
import com.sevennstack.autostay.housekeeping.domain.entity.CleaningTask;
import com.sevennstack.autostay.housekeeping.domain.enums.CleaningTaskStatus;
import com.sevennstack.autostay.housekeeping.domain.repository.CleaningTaskRepository;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DbCleaningTaskRepository implements CleaningTaskRepository {
    private static final String FROM = """
             FROM cleaning_task t JOIN room r ON r.id = t.room_id JOIN room_type rt ON rt.id = r.room_type_id
             LEFT JOIN user_account u ON u.id = t.housekeeper_id
            """;
    private static final String SELECT = "SELECT t.*, r.branch_id, r.number AS room_number, rt.name AS room_type, r.status AS room_status, u.full_name AS housekeeper_name";
    private final JdbcTemplate jdbcTemplate;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    public DbCleaningTaskRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.namedParameterJdbcTemplate = new NamedParameterJdbcTemplate(jdbcTemplate);
    }

    @Override
    public Optional<CleaningTask> findById(int id, boolean lock) {
        return jdbcTemplate.query("SELECT * FROM cleaning_task WHERE id = ?" + (lock ? " FOR UPDATE" : ""),
                (row, index) -> task(row), id).stream().findFirst();
    }

    @Override
    public Optional<CleaningTask> findByStay(int stayId) {
        return jdbcTemplate.query("SELECT * FROM cleaning_task WHERE stay_id = ?", (row, index) -> task(row), stayId)
                .stream().findFirst();
    }

    @Override
    public CleaningTaskDetails details(int id) {
        return jdbcTemplate.queryForObject(SELECT + FROM + " WHERE t.id = ?", (row, index) -> details(row), id);
    }

    @Override
    public PageResult<CleaningTaskDetails> search(int branchId, Integer assigneeId, CleaningTaskQuery query,
            Instant todayStart, Instant tomorrowStart) {
        String where = """
                 WHERE r.branch_id = :branchId AND t.status IN (:statuses)
                 AND (t.status <> 'COMPLETED' OR (t.completed_at >= :today AND t.completed_at < :tomorrow))
                """;
        var parameters = new MapSqlParameterSource("branchId", branchId)
                .addValue("statuses", query.statuses().stream().map(Enum::name).toList())
                .addValue("today", Timestamp.from(todayStart)).addValue("tomorrow", Timestamp.from(tomorrowStart));
        if (assigneeId != null) {
            where += " AND t.housekeeper_id = :assignee";
            parameters.addValue("assignee", assigneeId);
        }
        if (query.page().q() != null) {
            where += " AND (r.number ILIKE :q ESCAPE '!' OR rt.name ILIKE :q ESCAPE '!')";
            parameters.addValue("q", like(query.page().q()));
        }
        long total = namedParameterJdbcTemplate.queryForObject("SELECT count(*)" + FROM + where, parameters, Long.class);
        String column = switch (query.page().sort()) {
            case "id" -> "t.id";
            case "createdAt" -> "t.created_at";
            case "roomNumber" -> "r.number";
            case "status" -> "t.status";
            default -> throw new IllegalArgumentException("Unsupported cleaning sort");
        };
        String direction = query.page().direction().name();
        String order = " ORDER BY " + column + " " + direction + (column.equals("t.id") ? "" : ", t.id " + direction);
        parameters.addValue("size", query.page().size()).addValue("offset", query.page().offset());
        var content = namedParameterJdbcTemplate.query(SELECT + FROM + where + order + " LIMIT :size OFFSET :offset",
                parameters, (row, index) -> details(row));
        return new PageResult<>(content, query.page().page(), query.page().size(), total);
    }

    @Override
    public Optional<Integer> oldestQueued(int branchId) {
        return jdbcTemplate.query("""
                SELECT t.id FROM cleaning_task t JOIN room r ON r.id = t.room_id
                WHERE r.branch_id = ? AND t.status = 'PENDING' AND t.housekeeper_id IS NULL
                ORDER BY t.created_at, t.id LIMIT 1
                """, (row, index) -> row.getInt(1), branchId).stream().findFirst();
    }

    @Override
    public void lockAssignmentScope(int branchId) {
        // Compatible with FK key-share locks; serializes automatic and manual assignment in one branch.
        jdbcTemplate.queryForObject("SELECT id FROM branch WHERE id = ? FOR NO KEY UPDATE", Integer.class, branchId);
    }

    @Override
    public boolean completedStayMatches(int stayId, int roomId) {
        return jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM stay WHERE id = ? AND room_id = ? AND status = 'COMPLETED')",
                Boolean.class, stayId, roomId);
    }

    @Override
    public int create(int roomId, int stayId, Integer housekeeperId, Instant now) {
        try {
            return jdbcTemplate.queryForObject("""
                    INSERT INTO cleaning_task (room_id, stay_id, housekeeper_id, created_at, assigned_at, status)
                    VALUES (?, ?, ?, ?, ?, ?) RETURNING id
                    """, Integer.class, roomId, stayId, housekeeperId, Timestamp.from(now),
                    housekeeperId == null ? null : Timestamp.from(now), housekeeperId == null ? "PENDING" : "ASSIGNED");
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("cleaning_task_already_exists");
        }
    }

    @Override
    public void save(CleaningTask task) {
        jdbcTemplate.update("""
                UPDATE cleaning_task SET housekeeper_id = ?, assigned_by = ?, assigned_at = ?, started_at = ?,
                    completed_at = ?, status = ?, notes = ? WHERE id = ?
                """, task.getHousekeeperId(), task.getAssignedBy(), timestamp(task.getAssignedAt()), timestamp(task.getStartedAt()),
                timestamp(task.getCompletedAt()), task.getStatus().name(), task.getNotes(), task.getId());
    }

    private CleaningTaskDetails details(ResultSet row) throws SQLException {
        return new CleaningTaskDetails(task(row), row.getInt("branch_id"), row.getString("room_number"),
                row.getString("room_type"), RoomStatus.valueOf(row.getString("room_status")), row.getString("housekeeper_name"));
    }

    private CleaningTask task(ResultSet row) throws SQLException {
        return new CleaningTask(row.getInt("id"), row.getInt("room_id"), row.getObject("stay_id", Integer.class),
                row.getObject("housekeeper_id", Integer.class), row.getObject("assigned_by", Integer.class),
                instant(row, "created_at"), instant(row, "assigned_at"), instant(row, "started_at"),
                instant(row, "completed_at"), CleaningTaskStatus.valueOf(row.getString("status")), row.getString("notes"));
    }

    private Instant instant(ResultSet row, String column) throws SQLException {
        var value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private Timestamp timestamp(Instant instant) { return instant == null ? null : Timestamp.from(instant); }
    private String like(String value) { return "%" + value.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%"; }
}
