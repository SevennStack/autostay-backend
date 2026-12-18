package com.sevennstack.autostay.inventory.infrastructure.db;

import com.sevennstack.autostay.inventory.domain.dto.InventoryMovement;
import com.sevennstack.autostay.inventory.domain.dto.InventoryQuery;
import com.sevennstack.autostay.inventory.domain.dto.OrderStockItem;
import com.sevennstack.autostay.inventory.domain.enums.MovementType;
import com.sevennstack.autostay.inventory.domain.repository.InventoryMovementRepository;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DbInventoryMovementRepository implements InventoryMovementRepository {
    private static final String FROM = " FROM inventory_movement x JOIN product p ON p.id = x.product_id";
    private static final String SELECT = "SELECT x.*, p.name AS product_name";
    private static final RowMapper<InventoryMovement> MAPPER = (row, index) -> new InventoryMovement(
            row.getLong("id"), row.getInt("branch_id"), row.getInt("product_id"), row.getString("product_name"),
            MovementType.valueOf(row.getString("type")), row.getInt("quantity"), row.getObject("order_item_id", Integer.class),
            row.getInt("user_id"), row.getTimestamp("moved_at").toInstant(), row.getString("note"));
    private final JdbcTemplate jdbcTemplate;

    public DbInventoryMovementRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public PageResult<InventoryMovement> search(InventoryQuery query) {
        var sql = InventorySqlQuery.from(query);
        long total = jdbcTemplate.queryForObject("SELECT count(*)" + FROM + sql.where(), Long.class, sql.countParameters());
        var content = jdbcTemplate.query(SELECT + FROM + sql.where() + sql.order() + " LIMIT ? OFFSET ?",
                MAPPER, sql.pageParameters(query));
        return new PageResult<>(content, query.page(), query.size(), total);
    }

    @Override
    public InventoryMovement create(int branchId, int productId, MovementType type, int quantity,
            Integer orderItemId, int userId, Instant now, String note) {
        Long id = jdbcTemplate.queryForObject("""
                INSERT INTO inventory_movement (branch_id, product_id, type, quantity, order_item_id, user_id, moved_at, note)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, Long.class, branchId, productId, type.name(), quantity, orderItemId, userId, Timestamp.from(now), note);
        return jdbcTemplate.queryForObject(SELECT + FROM + " WHERE x.id = ?", MAPPER, id);
    }

    @Override
    public Optional<OrderStockItem> lockOrderItem(int orderItemId) {
        // Read-only integration projection. Only inventory tables are modified by this adapter.
        // Locking the item makes a repeated deduction for the same item idempotent.
        return jdbcTemplate.query("""
                SELECT i.id, r.branch_id, i.product_id, i.quantity,
                       (o.status <> 'CANCELLED' AND o.charge_id IS NULL AND s.status = 'ACTIVE') AS consumable,
                       (o.status IN ('PENDING', 'PREPARING') AND o.charge_id IS NULL
                           AND s.status = 'ACTIVE') AS cancelable
                FROM customer_order_item i JOIN customer_order o ON o.id = i.order_id
                JOIN stay s ON s.id = o.stay_id JOIN room r ON r.id = s.room_id
                WHERE i.id = ? FOR UPDATE OF i
                """, (row, index) -> new OrderStockItem(row.getInt("id"), row.getInt("branch_id"),
                        row.getInt("product_id"), row.getInt("quantity"), row.getBoolean("consumable"),
                        row.getBoolean("cancelable")), orderItemId)
                .stream().findFirst();
    }

    @Override
    public Optional<InventoryMovement> findExitByOrderItem(int orderItemId) {
        return jdbcTemplate.query(SELECT + FROM + " WHERE x.order_item_id = ? AND x.type = 'EXIT'",
                MAPPER, orderItemId).stream().findFirst();
    }

    /** {@inheritDoc} */
    @Override
    public Optional<InventoryMovement> findEntryByOrderItem(int orderItemId) {
        return jdbcTemplate.query(SELECT + FROM + " WHERE x.order_item_id = ? AND x.type = 'ENTRY'",
                MAPPER, orderItemId).stream().findFirst();
    }
}
