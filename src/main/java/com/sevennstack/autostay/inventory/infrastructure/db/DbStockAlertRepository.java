package com.sevennstack.autostay.inventory.infrastructure.db;

import com.sevennstack.autostay.inventory.domain.dto.InventoryQuery;
import com.sevennstack.autostay.inventory.domain.dto.StockAlert;
import com.sevennstack.autostay.inventory.domain.repository.StockAlertRepository;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DbStockAlertRepository implements StockAlertRepository {
    private static final String FROM = " FROM stock_alert x JOIN product p ON p.id = x.product_id";
    private static final RowMapper<StockAlert> MAPPER = (row, index) -> new StockAlert(row.getInt("id"),
            row.getInt("branch_id"), row.getInt("product_id"), row.getString("product_name"), row.getInt("stock"),
            row.getInt("minimum_stock"), row.getTimestamp("created_at").toInstant(), row.getBoolean("resolved"),
            row.getTimestamp("resolved_at") == null ? null : row.getTimestamp("resolved_at").toInstant());
    private final JdbcTemplate jdbcTemplate;

    public DbStockAlertRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public PageResult<StockAlert> search(InventoryQuery query) {
        var sql = InventorySqlQuery.from(query);
        long total = jdbcTemplate.queryForObject("SELECT count(*)" + FROM + sql.where(), Long.class, sql.countParameters());
        var content = jdbcTemplate.query("SELECT x.*, p.name AS product_name" + FROM + sql.where()
                + sql.order() + " LIMIT ? OFFSET ?", MAPPER, sql.pageParameters(query));
        return new PageResult<>(content, query.page(), query.size(), total);
    }
}
