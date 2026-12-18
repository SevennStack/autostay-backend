package com.sevennstack.autostay.audit.infrastructure.db;

import com.sevennstack.autostay.audit.infrastructure.http.dto.AuditLogResponse;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DbAuditLogRepository {
    private static final Map<String, String> TABLES = Map.of("stay", "stay", "charge", "charge", "payment", "payment",
            "cash_register_shift", "cash_register_shift", "cash_register_reopening", "cash_register_reopening",
            "reservation", "reservation", "customer_order", "customer_order", "customer_order_item", "customer_order_item",
            "rate", "rate", "overtime_rate", "overtime_rate");
    private final NamedParameterJdbcTemplate jdbc;

    public DbAuditLogRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    public PageResult<AuditLogResponse> findAll(String tableName, String operation, LocalDate from, LocalDate to,
            Long recordId, int page, int size) {
        var where = new StringBuilder(" WHERE 1=1");
        var params = new MapSqlParameterSource();
        if (tableName != null) { where.append(" AND a.table_name = :tableName"); params.addValue("tableName", TABLES.get(tableName)); }
        if (operation != null) { where.append(" AND a.operation = :operation"); params.addValue("operation", operation); }
        if (from != null) { where.append(" AND a.logged_at >= :from"); params.addValue("from", from.atStartOfDay()); }
        if (to != null) { where.append(" AND a.logged_at < :to"); params.addValue("to", to.plusDays(1).atStartOfDay()); }
        if (recordId != null) { where.append(" AND a.record_id = :recordId"); params.addValue("recordId", recordId); }
        long total = jdbc.queryForObject("SELECT count(*) FROM audit_log a" + where, params, Long.class);
        params.addValue("limit", size).addValue("offset", page * size);
        var rows = jdbc.query("""
                SELECT a.id, a.logged_at, u.full_name, r.name, a.operation, a.table_name, a.record_id,
                       a.old_values::text, a.new_values::text
                FROM audit_log a LEFT JOIN user_account u ON u.id = a.user_id
                    LEFT JOIN role r ON r.id = u.role_id
                """ + where + " ORDER BY a.logged_at DESC, a.id DESC LIMIT :limit OFFSET :offset", params,
                (rs, n) -> new AuditLogResponse(rs.getLong(1), rs.getTimestamp(2).toInstant(), rs.getString(3),
                        rs.getString(4), rs.getString(5), rs.getString(6), rs.getLong(7), json(rs.getString(8)), json(rs.getString(9))));
        return new PageResult<>(rows, page, size, total);
    }

    private static Map<String, Object> json(String value) {
        if (value == null) return null;
        // Audit snapshots are JSON objects. Keep primitive values typed without adding a JSON library.
        var result = new HashMap<String, Object>();
        var body = value.trim();
        if (body.length() < 2) return result;
        for (var entry : body.substring(1, body.length() - 1).split(",(?=\"[^\"]+\"\s*:)") ) {
            var separator = entry.indexOf(':');
            if (separator < 0) continue;
            var key = entry.substring(0, separator).trim().replaceAll("^\"|\"$", "");
            var raw = entry.substring(separator + 1).trim();
            if (raw.equals("null")) result.put(key, null);
            else if (raw.equals("true") || raw.equals("false")) result.put(key, Boolean.valueOf(raw));
            else if (raw.startsWith("\"") && raw.endsWith("\"")) result.put(key, raw.substring(1, raw.length() - 1));
            else try { result.put(key, raw.contains(".") ? Double.valueOf(raw) : Long.valueOf(raw)); }
            catch (NumberFormatException ignored) { result.put(key, raw); }
        }
        return result;
    }
}
