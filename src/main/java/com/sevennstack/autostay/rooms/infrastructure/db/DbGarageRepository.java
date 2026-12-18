package com.sevennstack.autostay.rooms.infrastructure.db;

import com.sevennstack.autostay.rooms.domain.dto.Garage;
import com.sevennstack.autostay.rooms.domain.repository.GarageRepository;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DbGarageRepository implements GarageRepository {
    private static final String SELECT = """
            SELECT g.id, g.branch_id, g.code, g.description, g.active, r.id AS room_id, r.number AS room_number
            FROM garage g
            LEFT JOIN room r ON r.branch_id = g.branch_id AND r.garage_number = g.code AND r.active
            """;
    private static final RowMapper<Garage> MAPPER = (row, index) -> new Garage(row.getInt("id"),
            row.getInt("branch_id"), row.getString("code"), row.getString("description"), row.getBoolean("active"),
            (Integer) row.getObject("room_id"), row.getString("room_number"));
    private final JdbcTemplate jdbcTemplate;

    public DbGarageRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<Garage> findByBranch(int branchId) {
        return jdbcTemplate.query(SELECT + " WHERE g.branch_id = ? ORDER BY length(g.code), g.code", MAPPER, branchId);
    }

    @Override
    public Optional<Garage> findById(int id) {
        return jdbcTemplate.query(SELECT + " WHERE g.id = ?", MAPPER, id).stream().findFirst();
    }

    @Override
    public Optional<Garage> findByCode(int branchId, String code) {
        return jdbcTemplate.query(SELECT + " WHERE g.branch_id = ? AND g.code = ?", MAPPER, branchId, code).stream().findFirst();
    }

    @Override
    public Garage create(int branchId, String code, String description) {
        try {
            Integer id = jdbcTemplate.queryForObject(
                    "INSERT INTO garage (branch_id, code, description) VALUES (?, ?, ?) RETURNING id",
                    Integer.class, branchId, code, description);
            return findById(id).orElseThrow();
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("garage_code_taken");
        }
    }

    @Override
    public Optional<Garage> update(int id, String description, boolean active) {
        int updated = jdbcTemplate.update("UPDATE garage SET description = ?, active = ? WHERE id = ?", description, active, id);
        return updated > 0 ? findById(id) : Optional.empty();
    }
}
