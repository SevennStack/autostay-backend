package com.sevennstack.autostay.identity.infrastructure.db;

import com.sevennstack.autostay.identity.domain.dto.HousekeeperDetails;
import com.sevennstack.autostay.identity.domain.repository.HousekeepingStaffRepository;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DbHousekeepingStaffRepository implements HousekeepingStaffRepository {
    private static final String FROM = " FROM user_account u JOIN role ro ON ro.id = u.role_id";
    private static final String WHERE = " WHERE u.branch_id = ? AND u.active AND ro.name = 'Camarera'";
    private static final String SELECT = """
            SELECT u.id, u.full_name, (SELECT count(*) FROM cleaning_task t JOIN room r ON r.id = t.room_id
                WHERE t.housekeeper_id = u.id AND r.branch_id = u.branch_id
                  AND t.status IN ('PENDING', 'ASSIGNED', 'IN_PROGRESS')) AS open_tasks
            """;
    private static final RowMapper<HousekeeperDetails> MAPPER = (row, index) -> new HousekeeperDetails(
            row.getInt("id"), row.getString("full_name"), row.getLong("open_tasks"));
    private final JdbcTemplate jdbcTemplate;

    public DbHousekeepingStaffRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<HousekeeperDetails> findActiveForShare(int branchId, int userId) {
        return jdbcTemplate.query(SELECT + FROM + WHERE + " AND u.id = ? FOR SHARE OF u", MAPPER, branchId, userId)
                .stream().findFirst();
    }

    @Override
    public Optional<HousekeeperDetails> leastLoadedForShare(int branchId) {
        // The caller serializes assignments for this branch before comparing committed workloads.
        return jdbcTemplate.query(SELECT + FROM + WHERE + " ORDER BY open_tasks, u.id LIMIT 1 FOR SHARE OF u", MAPPER, branchId)
                .stream().findFirst();
    }

    @Override
    public Optional<HousekeeperDetails> freeForShare(int branchId) {
        // Free means no open task at all; whoever has been idle the longest receives the next room.
        return jdbcTemplate.query(SELECT + FROM + WHERE + """
                 AND NOT EXISTS (SELECT 1 FROM cleaning_task t WHERE t.housekeeper_id = u.id
                                 AND t.status IN ('PENDING', 'ASSIGNED', 'IN_PROGRESS'))
                 ORDER BY (SELECT max(t.completed_at) FROM cleaning_task t WHERE t.housekeeper_id = u.id) NULLS FIRST, u.id
                 LIMIT 1 FOR SHARE OF u""", MAPPER, branchId).stream().findFirst();
    }

    @Override
    public PageResult<HousekeeperDetails> search(int branchId, String q, int page, int size, String sort, boolean ascending) {
        String where = WHERE;
        List<Object> parameters = new ArrayList<>();
        parameters.add(branchId);
        if (q != null) {
            where += " AND u.full_name ILIKE ? ESCAPE '!'";
            parameters.add("%" + q.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        }
        long total = jdbcTemplate.queryForObject("SELECT count(*)" + FROM + where, Long.class, parameters.toArray());
        String column = switch (sort) {
            case "id" -> "u.id";
            case "fullName" -> "u.full_name";
            case "openTasks" -> "open_tasks";
            default -> throw new IllegalArgumentException("Unsupported housekeeper sort");
        };
        String direction = ascending ? "ASC" : "DESC";
        String order = " ORDER BY " + column + " " + direction + (sort.equals("id") ? "" : ", u.id " + direction);
        parameters.add(size);
        parameters.add((long) page * size);
        var content = jdbcTemplate.query(SELECT + FROM + where + order + " LIMIT ? OFFSET ?", MAPPER, parameters.toArray());
        return new PageResult<>(content, page, size, total);
    }
}
