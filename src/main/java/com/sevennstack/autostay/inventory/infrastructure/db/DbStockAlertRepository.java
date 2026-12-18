package com.sevennstack.autostay.inventory.infrastructure.db;

import com.sevennstack.autostay.inventory.domain.dto.InventoryQuery;
import com.sevennstack.autostay.inventory.domain.dto.StockAlert;
import com.sevennstack.autostay.inventory.domain.repository.StockAlertRepository;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Reads historical and currently unresolved stock alerts from PostgreSQL. */
@Repository
public class DbStockAlertRepository implements StockAlertRepository {
    private static final String FROM = " FROM stock_alert x JOIN product p ON p.id = x.product_id";
    private static final RowMapper<StockAlert> MAPPER = new RowMapper<>() {
        /** Maps the alert snapshot and its resolution history. */
        @Override
        public StockAlert mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new StockAlert(row.getInt("id"), row.getInt("branch_id"), row.getInt("product_id"),
                    row.getString("product_name"), row.getInt("stock"), row.getInt("minimum_stock"),
                    instant(row, "created_at"), row.getBoolean("resolved"), nullableInstant(row, "resolved_at"));
        }
    };
    private final JdbcTemplate jdbcTemplate;

    /** Creates the stock alert adapter.
     *
     * @param jdbcTemplate JDBC query and update helper
     */
    public DbStockAlertRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** {@inheritDoc} */
    @Override
    public PageResult<StockAlert> search(InventoryQuery query) {
        var sql = InventorySqlQuery.from(query);
        long total = jdbcTemplate.queryForObject("SELECT count(*)" + FROM + sql.where(), Long.class, sql.countParameters());
        var content = jdbcTemplate.query("SELECT x.*, p.name AS product_name" + FROM + sql.where()
                + sql.order() + " LIMIT ? OFFSET ?", MAPPER, sql.pageParameters(query));
        return new PageResult<>(content, query.page(), query.size(), total);
    }

    /** {@inheritDoc} */
    @Override
    public List<StockAlert> findUnresolvedByBranchAndProducts(int branchId, List<Integer> productIds) {
        if (productIds.isEmpty()) {
            return List.of();
        }
        StringBuilder placeholders = new StringBuilder();
        List<Object> parameters = new ArrayList<>();
        parameters.add(branchId);
        for (int index = 0; index < productIds.size(); index++) {
            if (index > 0) {
                placeholders.append(", ");
            }
            placeholders.append("?");
            parameters.add(productIds.get(index));
        }
        String sql = "SELECT x.*, p.name AS product_name" + FROM
                + " WHERE x.branch_id = ? AND x.resolved = FALSE AND x.product_id IN (" + placeholders + ")"
                + " ORDER BY x.product_id, x.created_at, x.id";
        return jdbcTemplate.query(sql, MAPPER, parameters.toArray());
    }

    /** Reads a required timestamp as an instant. */
    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getTimestamp(column).toInstant();
    }

    /** Reads an optional timestamp as an instant. */
    private static Instant nullableInstant(ResultSet row, String column) throws SQLException {
        Timestamp value = row.getTimestamp(column);
        if (value == null) {
            return null;
        }
        return value.toInstant();
    }
}
