package com.sevennstack.autostay.housekeeping.infrastructure.db;

import com.sevennstack.autostay.housekeeping.domain.dto.HousekeepingListQuery;
import com.sevennstack.autostay.housekeeping.domain.dto.HousekeepingRoom;
import com.sevennstack.autostay.housekeeping.domain.repository.HousekeepingRoomRepository;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DbHousekeepingRoomRepository implements HousekeepingRoomRepository {
    private final JdbcTemplate jdbcTemplate;

    public DbHousekeepingRoomRepository(JdbcTemplate jdbcTemplate) { this.jdbcTemplate = jdbcTemplate; }

    @Override
    public PageResult<HousekeepingRoom> search(int branchId, HousekeepingListQuery query) {
        String from = " FROM room r JOIN room_type rt ON rt.id = r.room_type_id WHERE r.branch_id = ? AND r.active";
        List<Object> parameters = new ArrayList<>();
        parameters.add(branchId);
        if (query.q() != null) {
            from += " AND (r.number ILIKE ? ESCAPE '!' OR rt.name ILIKE ? ESCAPE '!')";
            String like = "%" + query.q().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            parameters.add(like);
            parameters.add(like);
        }
        long total = jdbcTemplate.queryForObject("SELECT count(*)" + from, Long.class, parameters.toArray());
        String column = switch (query.sort()) {
            case "id" -> "r.id";
            case "number" -> "r.number";
            case "roomType" -> "rt.name";
            default -> throw new IllegalArgumentException("Unsupported housekeeping room sort");
        };
        String direction = query.direction().name();
        parameters.add(query.size());
        parameters.add(query.offset());
        var content = jdbcTemplate.query("SELECT r.id, r.number, rt.name AS room_type, r.status" + from
                        + " ORDER BY " + column + " " + direction + (column.equals("r.id") ? "" : ", r.id " + direction) + " LIMIT ? OFFSET ?",
                (row, index) -> new HousekeepingRoom(row.getInt("id"), row.getString("number"), row.getString("room_type"),
                        RoomStatus.valueOf(row.getString("status"))), parameters.toArray());
        return new PageResult<>(content, query.page(), query.size(), total);
    }
}
