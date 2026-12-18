package com.sevennstack.autostay.orders.domain.dto;

import com.sevennstack.autostay.orders.domain.enums.OrderOrigin;
import com.sevennstack.autostay.orders.domain.enums.OrderStatus;
import java.time.Instant;

/** Represents a locked order header used for branch checks and state transitions.
 *
 * @param roomNumber room assigned to the order's stay
 */
public record OrderState(int id, int stayId, int branchId, String roomNumber, OrderOrigin origin,
        OrderStatus status, Integer deliveredBy, Instant orderedAt, Instant deliveredAt,
        Integer chargeId) {
}