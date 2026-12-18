package com.sevennstack.autostay.rooms.infrastructure.db;

import com.sevennstack.autostay.rooms.domain.dto.RoomQuery;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.rooms.domain.entity.Room;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.rooms.domain.repository.RoomRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.ArrayList;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Persists rooms and their operational status history. */
@Repository
public class DbRoomRepository implements RoomRepository {
    private static final RowMapper<Room> MAPPER = new RowMapper<>() {
        /** {@inheritDoc} */
        @Override
        public Room mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new Room(row.getInt("id"), row.getInt("branch_id"), row.getInt("room_type_id"),
                    row.getString("number"), row.getString("garage_number"),
                    RoomStatus.valueOf(row.getString("status")), row.getTimestamp("status_since").toInstant(),
                    row.getBoolean("active"), row.getString("maintenance_note"));
        }
    };
    private final JdbcTemplate jdbcTemplate;

    /** Creates the room JDBC adapter.
     *
     * @param jdbcTemplate database access helper
     */
    public DbRoomRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public PageResult<Room> search(RoomQuery query) {
        StringBuilder where = new StringBuilder(" WHERE branch_id = ?");
        List<Object> parameters = new ArrayList<>();
        parameters.add(query.branchId());
        if (query.roomTypeId() != null) {
            where.append(" AND room_type_id = ?");
            parameters.add(query.roomTypeId());
        }
        if (query.status() != null) {
            where.append(" AND status = ?");
            parameters.add(query.status().name());
        }
        if (query.active() != null) {
            where.append(" AND active = ?");
            parameters.add(query.active());
        }
        if (query.q() != null) {
            where.append(" AND (number ILIKE ? OR garage_number ILIKE ?)");
            parameters.add("%" + query.q() + "%");
            parameters.add("%" + query.q() + "%");
        }
        long total = jdbcTemplate.queryForObject("SELECT count(*) FROM room" + where,
                Long.class, parameters.toArray());
        // Identifiers and direction come only from enums, never raw request values.
        String column = switch (query.sort()) {
            case ID -> "id";
            case NUMBER -> "number";
            case GARAGE_NUMBER -> "garage_number";
            case ROOM_TYPE_ID -> "room_type_id";
            case STATUS -> "status";
            case STATUS_SINCE -> "status_since";
        };
        String direction = query.direction().name();
        String order = " ORDER BY " + column + " " + direction
                + (column.equals("id") ? "" : ", id " + direction);
        parameters.add(query.size());
        parameters.add(query.offset());
        List<Room> rooms = jdbcTemplate.query("SELECT * FROM room" + where + order + " LIMIT ? OFFSET ?",
                MAPPER, parameters.toArray());
        return new PageResult<>(rooms, query.page(), query.size(), total);
    }

    @Override
    public Optional<Room> findById(int id) {
        List<Room> rooms = jdbcTemplate.query("SELECT * FROM room WHERE id = ?", MAPPER, id);
        return firstOrEmpty(rooms);
    }

    @Override
    public Optional<Room> findByIdForUpdate(int id) {
        List<Room> rooms = jdbcTemplate.query("SELECT * FROM room WHERE id = ? FOR UPDATE", MAPPER, id);
        return firstOrEmpty(rooms);
    }

    @Override
    public int create(int branchId, int roomTypeId, String number, String garageNumber, Instant now) {
        try {
            return jdbcTemplate.queryForObject("""
                    INSERT INTO room (branch_id, room_type_id, number, garage_number, status_since)
                    VALUES (?, ?, ?, ?, ?) RETURNING id
                    """, Integer.class, branchId, roomTypeId, number, garageNumber, Timestamp.from(now));
        } catch (DuplicateKeyException exception) {
            throw duplicate(exception);
        }
    }

    @Override
    public void save(Room room) {
        try {
            jdbcTemplate.update("""
                    UPDATE room SET room_type_id = ?, number = ?, garage_number = ?, status = ?,
                        status_since = ?, active = ?, maintenance_note = ? WHERE id = ?
                    """, room.getRoomTypeId(), room.getNumber(), room.getGarageNumber(), room.getStatus().name(),
                    Timestamp.from(room.getStatusSince()), room.isActive(), room.getMaintenanceNote(), room.getId());
        } catch (DuplicateKeyException exception) {
            throw duplicate(exception);
        }
    }

    /** {@inheritDoc} */
    @Override
    public void recordStatusChange(Room room, RoomStatus previousStatus, Integer userId) {
        jdbcTemplate.update("""
                INSERT INTO room_status_history (room_id, previous_status, new_status, user_id, changed_at)
                VALUES (?, ?, ?, ?, ?)
                """, room.getId(), previousStatus.name(), room.getStatus().name(), userId,
                Timestamp.from(room.getStatusSince()));
    }

    /** Returns the first result as an optional value. */
    private Optional<Room> firstOrEmpty(List<Room> rooms) {
        if (rooms.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(rooms.getFirst());
    }

    private ConflictException duplicate(DuplicateKeyException exception) {
        String message = exception.getMostSpecificCause().getMessage();
        if (message != null) {
            if (message.contains("\"room_branch_id_number_key\"")) return new ConflictException("room_number_taken");
            if (message.contains("\"room_branch_id_garage_number_key\"")) return new ConflictException("garage_number_taken");
        }
        throw exception;
    }
}
