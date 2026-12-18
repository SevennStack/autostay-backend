package com.sevennstack.autostay.orders.infrastructure.db;

import com.sevennstack.autostay.orders.domain.dto.OrderCommand;
import com.sevennstack.autostay.orders.domain.dto.OrderDetails;
import com.sevennstack.autostay.orders.domain.dto.OrderItemDetails;
import com.sevennstack.autostay.orders.domain.dto.OrderState;
import com.sevennstack.autostay.orders.domain.dto.StayOrderTarget;
import com.sevennstack.autostay.orders.domain.enums.OrderOrigin;
import com.sevennstack.autostay.orders.domain.enums.OrderStatus;
import com.sevennstack.autostay.orders.domain.repository.OrderRepository;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Persists orders and historical item prices in the existing V11 tables. */
@Repository
public class DbOrderRepository implements OrderRepository {
    private static final String STATE_COLUMNS = "SELECT o.id, o.stay_id, r.branch_id, r.number AS room_number, "
            + "o.origin, o.status, o.ordered_at, o.delivered_by, o.delivered_at, o.charge_id "
            + "FROM customer_order o JOIN stay s ON s.id = o.stay_id JOIN room r ON r.id = s.room_id";
    private static final RowMapper<StayOrderTarget> STAY_MAPPER = new RowMapper<>() {
        /** Maps stay ownership and status for branch and lifecycle validation. */
        @Override
        public StayOrderTarget mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new StayOrderTarget(row.getInt("id"), row.getInt("branch_id"), row.getString("status"));
        }
    };
    private static final RowMapper<OrderState> ORDER_STATE_MAPPER = new RowMapper<>() {
        /** Maps the order header used by workflow operations. */
        @Override
        public OrderState mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new OrderState(row.getInt("id"), row.getInt("stay_id"), row.getInt("branch_id"),
                    row.getString("room_number"),
                    OrderOrigin.valueOf(row.getString("origin")), OrderStatus.valueOf(row.getString("status")),
                    row.getObject("delivered_by", Integer.class), instant(row, "ordered_at"),
                    nullableInstant(row, "delivered_at"), row.getObject("charge_id", Integer.class));
        }
    };
    private static final RowMapper<OrderItemDetails> ITEM_MAPPER = new RowMapper<>() {
        /** Maps an order line including the immutable unit price and generated subtotal. */
        @Override
        public OrderItemDetails mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new OrderItemDetails(row.getInt("id"), row.getInt("product_id"),
                    row.getString("product_name"), row.getInt("quantity"),
                    row.getBigDecimal("unit_price"), row.getBigDecimal("subtotal"));
        }
    };
    private static final RowMapper<Integer> ID_MAPPER = new RowMapper<>() {
        /** Maps an identifier returned by an insert. */
        @Override
        public Integer mapRow(ResultSet row, int rowNumber) throws SQLException {
            return row.getInt(1);
        }
    };

    private final JdbcTemplate jdbcTemplate;

    /** Creates the JDBC order repository.
     *
     * @param jdbcTemplate JDBC query and update helper
     */
    public DbOrderRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** {@inheritDoc} */
    @Override
    public Optional<StayOrderTarget> findStay(int stayId) {
        List<StayOrderTarget> stays = jdbcTemplate.query("SELECT s.id, r.branch_id, s.status "
                + "FROM stay s JOIN room r ON r.id = s.room_id WHERE s.id = ?", STAY_MAPPER, stayId);
        if (stays.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(stays.get(0));
    }

    /** {@inheritDoc} */
    @Override
    public Optional<StayOrderTarget> lockStay(int stayId) {
        List<StayOrderTarget> stays = jdbcTemplate.query("SELECT s.id, r.branch_id, s.status "
                + "FROM stay s JOIN room r ON r.id = s.room_id WHERE s.id = ? FOR UPDATE OF s",
                STAY_MAPPER, stayId);
        if (stays.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(stays.get(0));
    }

    /** {@inheritDoc} */
    @Override
    public int createOrder(int registeredBy, OrderCommand command) {
        Integer id = jdbcTemplate.queryForObject("INSERT INTO customer_order "
                        + "(stay_id, registered_by, origin) VALUES (?, ?, ?) RETURNING id",
                Integer.class, command.stayId(), registeredBy, command.origin().name());
        return id;
    }

    /** {@inheritDoc} */
    @Override
    public int createItem(int orderId, int productId, int quantity, BigDecimal unitPrice) {
        Integer id = jdbcTemplate.queryForObject("INSERT INTO customer_order_item "
                        + "(order_id, product_id, quantity, unit_price) VALUES (?, ?, ?, ?) RETURNING id",
                Integer.class, orderId, productId, quantity, unitPrice);
        return id;
    }

    /** {@inheritDoc} */
    @Override
    public Optional<OrderState> lockOrder(int orderId) {
        List<OrderState> orders = jdbcTemplate.query(
                STATE_COLUMNS + " WHERE o.id = ? FOR UPDATE OF o", ORDER_STATE_MAPPER, orderId);
        if (orders.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(orders.get(0));
    }

    /** {@inheritDoc} */
    @Override
    public Optional<OrderDetails> findOrder(int orderId) {
        List<OrderState> orders = jdbcTemplate.query(STATE_COLUMNS + " WHERE o.id = ?",
                ORDER_STATE_MAPPER, orderId);
        if (orders.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(details(orders.get(0)));
    }

    /** {@inheritDoc} */
    @Override
    public List<OrderDetails> findOrdersForStay(int stayId) {
        List<OrderState> states = jdbcTemplate.query(STATE_COLUMNS + " WHERE o.stay_id = ? "
                + "ORDER BY o.ordered_at, o.id", ORDER_STATE_MAPPER, stayId);
        return details(states);
    }

    /** {@inheritDoc} */
    @Override
    public List<OrderDetails> findOrdersByBranch(int branchId, OrderStatus status) {
        String sql = STATE_COLUMNS + " WHERE r.branch_id = ?";
        List<OrderState> states;
        if (status == null) {
            states = jdbcTemplate.query(sql + " ORDER BY o.ordered_at, o.id", ORDER_STATE_MAPPER, branchId);
        } else {
            states = jdbcTemplate.query(sql + " AND o.status = ? ORDER BY o.ordered_at, o.id",
                    ORDER_STATE_MAPPER, branchId, status.name());
        }
        return details(states);
    }

    /** {@inheritDoc} */
    @Override
    public List<OrderDetails> findOpenOrders(int branchId) {
        List<OrderState> states = jdbcTemplate.query(STATE_COLUMNS + " WHERE r.branch_id = ? "
                + "AND o.status IN ('PENDING', 'PREPARING') ORDER BY o.ordered_at, o.id",
                ORDER_STATE_MAPPER, branchId);
        return details(states);
    }

    /** {@inheritDoc} */
    @Override
    public List<OrderState> lockOrdersForStay(int stayId) {
        return jdbcTemplate.query(STATE_COLUMNS + " WHERE o.stay_id = ? ORDER BY o.id FOR UPDATE OF o",
                ORDER_STATE_MAPPER, stayId);
    }

    /** {@inheritDoc} */
    @Override
    public boolean updateStatus(int orderId, OrderStatus status, Integer deliveredBy, Instant deliveredAt) {
        Timestamp deliveredTimestamp = deliveredAt == null ? null : Timestamp.from(deliveredAt);
        return jdbcTemplate.update("UPDATE customer_order SET status = ?, delivered_by = ?, delivered_at = ? "
                        + "WHERE id = ?", status.name(), deliveredBy, deliveredTimestamp, orderId) == 1;
    }

    /** {@inheritDoc} */
    @Override
    public int attachToCharge(int stayId, int chargeId) {
        return jdbcTemplate.update("UPDATE customer_order SET charge_id = ? WHERE stay_id = ? "
                + "AND status <> 'CANCELLED' AND charge_id IS NULL", chargeId, stayId);
    }

    /** {@inheritDoc} */
    @Override
    public BigDecimal calculateConsumption(int stayId) {
        BigDecimal total = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(i.subtotal), 0) "
                + "FROM customer_order_item i JOIN customer_order o ON o.id = i.order_id "
                + "WHERE o.stay_id = ? AND o.status <> 'CANCELLED'", BigDecimal.class, stayId);
        if (total == null) {
            return BigDecimal.ZERO;
        }
        return total;
    }

    /** Loads all items and totals for a set of order headers. */
    private List<OrderDetails> details(List<OrderState> states) {
        List<OrderDetails> orders = new ArrayList<>();
        for (OrderState state : states) {
            orders.add(details(state));
        }
        return orders;
    }

    /** Loads an order's lines and calculates its displayed total from persisted subtotals. */
    private OrderDetails details(OrderState state) {
        List<OrderItemDetails> items = jdbcTemplate.query("SELECT i.id, i.product_id, p.name AS product_name, "
                        + "i.quantity, i.unit_price, i.subtotal FROM customer_order_item i "
                        + "JOIN product p ON p.id = i.product_id WHERE i.order_id = ? ORDER BY i.id",
                ITEM_MAPPER, state.id());

        // Use the database-generated historical subtotals rather than current catalog prices.
        BigDecimal total = BigDecimal.ZERO;
        for (OrderItemDetails item : items) {
            total = total.add(item.subtotal());
        }
        return new OrderDetails(state.id(), state.stayId(), state.roomNumber(), state.origin(), state.status(), state.orderedAt(),
                state.deliveredBy(), state.deliveredAt(), state.chargeId(), items, total);
    }

    /** Reads a non-null timestamp as an instant. */
    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getTimestamp(column).toInstant();
    }

    /** Reads a nullable timestamp as an instant. */
    private static Instant nullableInstant(ResultSet row, String column) throws SQLException {
        Timestamp value = row.getTimestamp(column);
        if (value == null) {
            return null;
        }
        return value.toInstant();
    }
}