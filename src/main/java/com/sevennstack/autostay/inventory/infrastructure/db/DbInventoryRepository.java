package com.sevennstack.autostay.inventory.infrastructure.db;

import com.sevennstack.autostay.inventory.domain.dto.InventoryQuery;
import com.sevennstack.autostay.inventory.domain.dto.StockItem;
import com.sevennstack.autostay.inventory.domain.repository.InventoryRepository;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DbInventoryRepository implements InventoryRepository {
    private static final String FROM = " FROM inventory x JOIN product p ON p.id = x.product_id JOIN product_category c ON c.id = p.category_id";
    private static final String SELECT = "SELECT x.*, p.name AS product_name, p.active AS product_active, c.name AS category_name";
    private static final RowMapper<StockItem> MAPPER = (row, index) -> new StockItem(
            row.getInt("branch_id"), row.getInt("product_id"), row.getString("product_name"),
            row.getBoolean("product_active"), row.getInt("stock"), row.getInt("minimum_stock"),
            row.getInt("stock") < row.getInt("minimum_stock"), row.getString("category_name"));
    private final JdbcTemplate jdbcTemplate;

    public DbInventoryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public PageResult<StockItem> search(InventoryQuery query) {
        var sql = InventorySqlQuery.from(query);
        long total = jdbcTemplate.queryForObject("SELECT count(*)" + FROM + sql.where(), Long.class, sql.countParameters());
        var content = jdbcTemplate.query(SELECT + FROM + sql.where() + sql.order() + " LIMIT ? OFFSET ?",
                MAPPER, sql.pageParameters(query));
        return new PageResult<>(content, query.page(), query.size(), total);
    }

    @Override
    public Optional<StockItem> find(int branchId, int productId, boolean lock) {
        return jdbcTemplate.query(SELECT + FROM + " WHERE x.branch_id = ? AND x.product_id = ?"
                        + (lock ? " FOR UPDATE OF x" : ""), MAPPER, branchId, productId).stream().findFirst();
    }

    /** {@inheritDoc} */
    @Override
    public List<StockItem> findByBranchAndProducts(int branchId, List<Integer> productIds) {
        if (productIds.isEmpty()) {
            return List.of();
        }

        // Bind every product ID separately while keeping this catalog read to one database round trip.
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
        String sql = SELECT + FROM + " WHERE x.branch_id = ? AND x.product_id IN (" + placeholders + ")"
                + " ORDER BY x.product_id";
        return jdbcTemplate.query(sql, MAPPER, parameters.toArray());
    }

    @Override
    public boolean branchExists(int branchId) {
        return jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM branch WHERE id = ?)", Boolean.class, branchId);
    }

    @Override
    public boolean activeProductExists(int productId) {
        return jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM product WHERE id = ? AND active)", Boolean.class, productId);
    }

    @Override
    public boolean create(int branchId, int productId, int minimumStock) {
        return jdbcTemplate.update("""
                INSERT INTO inventory (branch_id, product_id, minimum_stock) VALUES (?, ?, ?)
                ON CONFLICT (branch_id, product_id) DO NOTHING
                """, branchId, productId, minimumStock) == 1;
    }

    @Override
    public void setStock(int branchId, int productId, int stock) {
        jdbcTemplate.update("UPDATE inventory SET stock = ? WHERE branch_id = ? AND product_id = ?", stock, branchId, productId);
    }

    @Override
    public void setMinimumStock(int branchId, int productId, int minimumStock) {
        jdbcTemplate.update("UPDATE inventory SET minimum_stock = ? WHERE branch_id = ? AND product_id = ?",
                minimumStock, branchId, productId);
    }

    @Override
    public void reconcileAlerts(int branchId, int productId, Instant now) {
        // Preserve historical snapshots; close alerts when replenished or when their threshold is superseded.
        jdbcTemplate.update("""
                UPDATE stock_alert a SET resolved = TRUE, resolved_at = ?
                FROM inventory i WHERE i.branch_id = a.branch_id AND i.product_id = a.product_id
                  AND a.branch_id = ? AND a.product_id = ? AND NOT a.resolved
                  AND (i.stock >= i.minimum_stock OR a.minimum_stock <> i.minimum_stock)
                """, Timestamp.from(now), branchId, productId);
    }
}
