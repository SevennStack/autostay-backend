package com.sevennstack.autostay.rooms.infrastructure.db;

import com.sevennstack.autostay.rooms.domain.dto.RoomType;
import com.sevennstack.autostay.rooms.domain.repository.RoomTypeRepository;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DbRoomTypeRepository implements RoomTypeRepository {
    private static final RowMapper<RoomType> MAPPER = (row, index) -> new RoomType(
            row.getInt("id"), row.getString("name"), row.getString("description"));
    private final JdbcTemplate jdbcTemplate;

    public DbRoomTypeRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<RoomType> findCatalog() {
        return jdbcTemplate.query("SELECT id, name, description FROM room_type ORDER BY id", MAPPER);
    }

    @Override
    public Optional<RoomType> findById(int id) {
        return jdbcTemplate.query("SELECT id, name, description FROM room_type WHERE id = ?", MAPPER, id)
                .stream().findFirst();
    }

    @Override
    public List<RoomType> findByIds(Set<Integer> ids) {
        if (ids.isEmpty()) return List.of();
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        return jdbcTemplate.query("SELECT id, name, description FROM room_type WHERE id IN (" + placeholders + ")",
                MAPPER, ids.toArray());
    }
}
