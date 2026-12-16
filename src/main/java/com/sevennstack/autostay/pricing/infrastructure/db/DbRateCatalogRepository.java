package com.sevennstack.autostay.pricing.infrastructure.db;

import com.sevennstack.autostay.pricing.domain.dto.RateCatalogEntry;
import com.sevennstack.autostay.pricing.domain.dto.RateCatalogQuery;
import com.sevennstack.autostay.pricing.domain.enums.RateKind;
import com.sevennstack.autostay.pricing.domain.repository.RateCatalogRepository;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DbRateCatalogRepository implements RateCatalogRepository {
    private static final String CATALOG = """
            FROM (
                SELECT r.id, 'SHIFT' AS kind, r.room_type_id, t.name AS room_type,
                    r.stay_shift_id, s.code AS stay_shift_code, s.name AS stay_shift,
                    r.amount, r.valid_from, r.valid_until
                FROM rate r JOIN room_type t ON t.id = r.room_type_id
                    JOIN stay_shift s ON s.id = r.stay_shift_id
                UNION ALL
                SELECT r.id, 'OVERTIME' AS kind, r.room_type_id, t.name AS room_type,
                    NULL AS stay_shift_id, NULL AS stay_shift_code, NULL AS stay_shift,
                    r.hourly_amount AS amount, r.valid_from, r.valid_until
                FROM overtime_rate r JOIN room_type t ON t.id = r.room_type_id
            ) catalog
            """;
    private static final RowMapper<RateCatalogEntry> MAPPER = (row, index) -> new RateCatalogEntry(
            row.getInt("id"), RateKind.valueOf(row.getString("kind")), row.getInt("room_type_id"),
            row.getString("room_type"), row.getObject("stay_shift_id", Integer.class),
            row.getString("stay_shift_code"), row.getString("stay_shift"), row.getBigDecimal("amount"),
            row.getObject("valid_from", LocalDate.class), row.getObject("valid_until", LocalDate.class));
    private final JdbcTemplate jdbcTemplate;

    public DbRateCatalogRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public PageResult<RateCatalogEntry> search(RateCatalogQuery query) {
        StringBuilder where = new StringBuilder(" WHERE valid_from <= ? AND (valid_until IS NULL OR valid_until >= ?)");
        List<Object> parameters = new ArrayList<>(List.of(query.asOfDate(), query.asOfDate()));
        if (query.roomTypeId() != null) {
            where.append(" AND room_type_id = ?");
            parameters.add(query.roomTypeId());
        }
        if (query.stayShiftId() != null) {
            where.append(" AND stay_shift_id = ?");
            parameters.add(query.stayShiftId());
        }
        if (query.kind() != null) {
            where.append(" AND kind = ?");
            parameters.add(query.kind().name());
        }
        long total = jdbcTemplate.queryForObject("SELECT count(*) " + CATALOG + where,
                Long.class, parameters.toArray());
        String column = switch (query.sort()) {
            case "roomTypeId" -> "room_type_id";
            case "stayShiftId" -> "stay_shift_id";
            case "amount" -> "amount";
            case "validFrom" -> "valid_from";
            default -> "id";
        };
        // IDs belong to two tables, so kind plus id provides the final unique tie-breaker.
        String order = " ORDER BY " + column + " " + query.direction() + " NULLS LAST, kind "
                + query.direction() + (column.equals("id") ? "" : ", id " + query.direction());
        parameters.add(query.size());
        parameters.add(query.offset());
        List<RateCatalogEntry> content = jdbcTemplate.query("SELECT * " + CATALOG + where + order + " LIMIT ? OFFSET ?",
                MAPPER, parameters.toArray());
        return new PageResult<>(content, query.page(), query.size(), total);
    }
}
