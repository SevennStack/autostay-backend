package com.sevennstack.autostay.rooms.infrastructure.db;

import com.sevennstack.autostay.rooms.domain.dto.BoardCleaningDetails;
import com.sevennstack.autostay.rooms.domain.dto.BoardReservationDetails;
import com.sevennstack.autostay.rooms.domain.dto.BoardRoomDetails;
import com.sevennstack.autostay.rooms.domain.dto.BoardStayDetails;
import com.sevennstack.autostay.rooms.domain.repository.RoomBoardRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Implements the read-only room-board projection using PostgreSQL. */
@Repository
public class DbRoomBoardRepository implements RoomBoardRepository {
    // Bounded read-only integration projection. Operational writes stay in their owning modules.
    private static final String PROJECTION = """
            SELECT b.room_id AS id, b.branch_id, r.room_type_id, b.number, b.garage_number, b.room_type,
                   b.status, b.status_since, b.maintenance_note, b.stay_id, b.stay_shift_code,
                   b.masked_license_plate, b.check_in_at, b.scheduled_end_at,
                   rv.id AS reservation_id, b.expected_arrival_at,
                   ct.id AS cleaning_id, ct.status AS cleaning_status, ct.housekeeper_id,
                   u.full_name AS housekeeper_name, ct.created_at AS cleaning_created_at,
                   ct.assigned_at AS cleaning_assigned_at, ct.started_at AS cleaning_started_at
            FROM v_room_board b JOIN room r ON r.id = b.room_id
            LEFT JOIN reservation rv ON rv.room_id = b.room_id AND rv.status = 'PENDING'
            LEFT JOIN cleaning_task ct ON ct.room_id = b.room_id AND ct.status IN ('PENDING', 'ASSIGNED', 'IN_PROGRESS')
            LEFT JOIN user_account u ON u.id = ct.housekeeper_id
            """;
    private final NamedParameterJdbcTemplate jdbcTemplate;

    /** Creates the room-board JDBC adapter.
     *
     * @param jdbcTemplate named-parameter database access helper
     */
    public DbRoomBoardRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** {@inheritDoc} */
    @Override
    public Map<Integer, BoardRoomDetails> findDetails(Set<Integer> roomIds) {
        if (roomIds.isEmpty()) {
            return Map.of();
        }
        List<BoardRoomDetails> rows = jdbcTemplate.query(PROJECTION + " WHERE b.room_id IN (:ids)",
                Map.of("ids", roomIds), new RowMapper<>() {
                    @Override
                    public BoardRoomDetails mapRow(ResultSet row, int rowNumber) throws SQLException {
                        return details(row);
                    }
                });
        Map<Integer, BoardRoomDetails> detailsByRoom = new HashMap<>();
        for (BoardRoomDetails item : rows) {
            detailsByRoom.put(item.roomId(), item);
        }
        return Map.copyOf(detailsByRoom);
    }

    /** {@inheritDoc} */
    @Override
    public String revision(int branchId, Instant now, int shiftAlertMinutes) {
        // Hash in PostgreSQL: no unbounded room collection is loaded into application memory.
        // Exclude ticking counters; include only lifecycle data, configuration and alert transitions.
        String sql = """
                SELECT md5(COALESCE(jsonb_agg(to_jsonb(snapshot) ORDER BY snapshot.id)::text, '[]') || :minutes::text)
                FROM (
                    SELECT details.*, CASE
                        WHEN stay_id IS NULL THEN NULL
                        WHEN scheduled_end_at <= :now THEN 'EXPIRED'
                        WHEN scheduled_end_at <= :warning THEN 'EXPIRING_SOON'
                        ELSE 'ON_TIME' END AS shift_alert
                    FROM (
                """ + PROJECTION + " WHERE b.branch_id = :branchId) details) snapshot";
        var parameters = new MapSqlParameterSource("branchId", branchId)
                .addValue("minutes", shiftAlertMinutes)
                .addValue("now", Timestamp.from(now))
                .addValue("warning", Timestamp.from(now.plus(Duration.ofMinutes(shiftAlertMinutes))));
        return jdbcTemplate.queryForObject(sql, parameters, String.class);
    }

    /** Maps a projection row into its typed board details. */
    private BoardRoomDetails details(ResultSet row) throws SQLException {
        var stay = row.getObject("stay_id") == null ? null : new BoardStayDetails(row.getInt("stay_id"),
                row.getString("masked_license_plate"), row.getString("stay_shift_code"),
                instant(row, "check_in_at"), instant(row, "scheduled_end_at"));
        var reservation = row.getObject("reservation_id") == null ? null : new BoardReservationDetails(
                row.getInt("reservation_id"), instant(row, "expected_arrival_at"));
        var cleaning = row.getObject("cleaning_id") == null ? null : new BoardCleaningDetails(
                row.getInt("cleaning_id"), row.getString("cleaning_status"), row.getObject("housekeeper_id", Integer.class),
                row.getString("housekeeper_name"), instant(row, "cleaning_created_at"),
                instant(row, "cleaning_assigned_at"), instant(row, "cleaning_started_at"));
        return new BoardRoomDetails(row.getInt("id"), stay, reservation, cleaning);
    }

    /** Reads a nullable timestamp as an instant.
     *
     * @param row current database row
     * @param column timestamp column
     * @return timestamp value, or null
     * @throws SQLException when the column cannot be read
     */
    private Instant instant(ResultSet row, String column) throws SQLException {
        var timestamp = row.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }
}
