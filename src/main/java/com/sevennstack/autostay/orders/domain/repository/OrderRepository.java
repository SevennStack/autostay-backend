package com.sevennstack.autostay.orders.domain.repository;

import com.sevennstack.autostay.orders.domain.dto.OrderCommand;
import com.sevennstack.autostay.orders.domain.dto.OrderDetails;
import com.sevennstack.autostay.orders.domain.dto.OrderState;
import com.sevennstack.autostay.orders.domain.dto.StayOrderTarget;
import com.sevennstack.autostay.orders.domain.enums.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Defines persistence operations for orders and their checkout association. */
public interface OrderRepository {
    /** Finds a stay's branch and status without taking a write lock. */
    Optional<StayOrderTarget> findStay(int stayId);

    /** Locks a stay while a reception order is created or checkout is prepared. */
    Optional<StayOrderTarget> lockStay(int stayId);

    /** Inserts an order header and returns its generated identifier. */
    int createOrder(int registeredBy, OrderCommand command);

    /** Inserts a line with the catalog price captured when the order was placed. */
    int createItem(int orderId, int productId, int quantity, BigDecimal unitPrice);

    /** Finds and locks an order header for an atomic state transition. */
    Optional<OrderState> lockOrder(int orderId);

    /** Finds an order and its price-snapshotted lines. */
    Optional<OrderDetails> findOrder(int orderId);

    /** Lists all orders for a stay in chronological order. */
    List<OrderDetails> findOrdersForStay(int stayId);

    /** Lists orders for one branch, optionally filtered by kitchen status. */
    List<OrderDetails> findOrdersByBranch(int branchId, OrderStatus status);

    /** Lists kitchen orders in PENDING or PREPARING state for one branch. */
    List<OrderDetails> findOpenOrders(int branchId);

    /** Locks every order belonging to a stay in stable identifier order. */
    List<OrderState> lockOrdersForStay(int stayId);

    /** Updates the order state and delivery audit fields. */
    boolean updateStatus(int orderId, OrderStatus status, Integer deliveredBy, Instant deliveredAt);

    /** Associates all non-cancelled, currently uncharged orders with a charge. */
    int attachToCharge(int stayId, int chargeId);

    /** Calculates the total of all non-cancelled order lines for a stay. */
    BigDecimal calculateConsumption(int stayId);
}