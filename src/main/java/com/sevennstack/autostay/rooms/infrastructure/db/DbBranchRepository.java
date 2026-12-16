package com.sevennstack.autostay.rooms.infrastructure.db;

import com.sevennstack.autostay.rooms.domain.dto.Branch;
import com.sevennstack.autostay.rooms.domain.dto.BranchQuery;
import com.sevennstack.autostay.rooms.domain.enums.BranchSort;
import com.sevennstack.autostay.rooms.domain.repository.BranchRepository;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DbBranchRepository implements BranchRepository {
    private static final RowMapper<Branch> MAPPER = (row, index) -> new Branch(row.getInt("id"),
            row.getString("name"), row.getString("address"), row.getString("phone"));
    private final JdbcTemplate jdbcTemplate;

    public DbBranchRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<Branch> findById(int id) {
        return jdbcTemplate.query("SELECT id, name, address, phone FROM branch WHERE id = ?", MAPPER, id).stream().findFirst();
    }

    @Override
    public Branch create(String name, String address, String phone) {
        try {
            return jdbcTemplate.queryForObject("INSERT INTO branch (name, address, phone) VALUES (?, ?, ?) RETURNING id, name, address, phone",
                    MAPPER, name, address, phone);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("branch_name_taken");
        }
    }

    @Override
    public Optional<Branch> update(int id, String name, String address, String phone) {
        try {
            return jdbcTemplate.query("UPDATE branch SET name = ?, address = ?, phone = ? WHERE id = ? RETURNING id, name, address, phone",
                    MAPPER, name, address, phone, id).stream().findFirst();
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("branch_name_taken");
        }
    }

    @Override
    public boolean delete(int id) {
        try {
            return jdbcTemplate.update("DELETE FROM branch WHERE id = ?", id) > 0;
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException("branch_in_use");
        }
    }

    @Override
    public PageResult<Branch> search(BranchQuery query) {
        StringBuilder where = new StringBuilder(" WHERE TRUE");
        List<Object> parameters = new ArrayList<>();
        if (query.branchId() != null) {
            where.append(" AND id = ?");
            parameters.add(query.branchId());
        }
        if (query.q() != null) {
            // Escape LIKE metacharacters so q always means a literal substring.
            where.append(" AND name ILIKE ? ESCAPE '!'");
            parameters.add("%" + query.q().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        }
        long total = jdbcTemplate.queryForObject("SELECT count(*) FROM branch" + where, Long.class, parameters.toArray());
        String column = query.sort() == BranchSort.ID ? "id" : "name";
        String direction = query.direction().name();
        String order = " ORDER BY " + column + " " + direction
                + (query.sort() == BranchSort.ID ? "" : ", id " + direction);
        parameters.add(query.size());
        parameters.add(query.offset());
        List<Branch> content = jdbcTemplate.query("SELECT id, name, address, phone FROM branch" + where + order + " LIMIT ? OFFSET ?",
                MAPPER, parameters.toArray());
        return new PageResult<>(content, query.page(), query.size(), total);
    }
}
