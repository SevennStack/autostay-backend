package com.sevennstack.autostay.billing.infrastructure.db;

import com.sevennstack.autostay.billing.domain.dto.StaffShiftDetails;
import com.sevennstack.autostay.billing.domain.dto.StaffShiftSummary;
import com.sevennstack.autostay.billing.domain.repository.StaffShiftRepository;
import java.time.LocalTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Implements staff-shift catalog persistence with PostgreSQL and JDBC. */
@Repository
public class DbStaffShiftRepository implements StaffShiftRepository {
    private final JdbcTemplate jdbcTemplate;

    /** Creates the staff-shift JDBC adapter.
     *
     * @param jdbcTemplate database access helper
     */
    public DbStaffShiftRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** {@inheritDoc} */
    @Override
    public List<StaffShiftSummary> findSummaries() {
        return jdbcTemplate.query("""
                SELECT ss.id, ss.name, ss.start_time, ss.end_time,
                       (SELECT count(*) FROM user_account u WHERE u.staff_shift_id = ss.id AND u.active) AS assigned
                FROM staff_shift ss
                ORDER BY ss.start_time, ss.id
                """, (row, number) -> new StaffShiftSummary(row.getInt("id"), row.getString("name"),
                row.getObject("start_time", LocalTime.class), row.getObject("end_time", LocalTime.class),
                row.getInt("assigned")));
    }

    /** {@inheritDoc} */
    @Override
    public List<StaffShiftDetails> lockAll() {
        return jdbcTemplate.query("SELECT id, name, start_time, end_time FROM staff_shift ORDER BY id FOR UPDATE",
                (row, number) -> new StaffShiftDetails(row.getInt("id"), row.getString("name"),
                        row.getObject("start_time", LocalTime.class), row.getObject("end_time", LocalTime.class)));
    }

    /** {@inheritDoc} */
    @Override
    public void updateTimes(int id, LocalTime startTime, LocalTime endTime) {
        jdbcTemplate.update("UPDATE staff_shift SET start_time = ?, end_time = ? WHERE id = ?", startTime, endTime, id);
    }
}
