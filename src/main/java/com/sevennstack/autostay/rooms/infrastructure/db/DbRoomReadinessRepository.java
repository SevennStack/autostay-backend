package com.sevennstack.autostay.rooms.infrastructure.db;

import com.sevennstack.autostay.rooms.domain.dto.RoomReadiness;
import com.sevennstack.autostay.rooms.domain.repository.RoomReadinessRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DbRoomReadinessRepository implements RoomReadinessRepository {
    private final JdbcTemplate jdbcTemplate;

    public DbRoomReadinessRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public RoomReadiness inspect(int roomId) {
        // Read-only lifecycle guard; cleaning and fault writes remain owned by housekeeping.
        return jdbcTemplate.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM fault_report WHERE room_id = ? AND status <> 'RESOLVED') AS fault,
                    EXISTS (SELECT 1 FROM cleaning_task WHERE room_id = ?
                        AND status IN ('PENDING', 'ASSIGNED', 'IN_PROGRESS')) AS cleaning,
                    (SELECT left(description, 200) FROM fault_report
                        WHERE room_id = ? AND status <> 'RESOLVED' ORDER BY id LIMIT 1) AS note
                """, (row, index) -> new RoomReadiness(row.getBoolean("fault"), row.getBoolean("cleaning"),
                        row.getString("note")), roomId, roomId, roomId);
    }
}
