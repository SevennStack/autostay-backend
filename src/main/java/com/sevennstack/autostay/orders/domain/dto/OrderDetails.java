package com.sevennstack.autostay.orders.domain.dto;

import com.sevennstack.autostay.orders.domain.enums.OrderOrigin;
import com.sevennstack.autostay.orders.domain.enums.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Represents an order, its room, and immutable price snapshots for API and checkout use.
 *
 * @param roomNumber room assigned to the order's stay
 */
public record OrderDetails(int id, int stayId, String roomNumber, OrderOrigin origin, OrderStatus status,
        Instant orderedAt, Integer deliveredBy, Instant deliveredAt, Integer chargeId,
        List<OrderItemDetails> items, BigDecimal total) {
}