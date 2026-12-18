package com.sevennstack.autostay.orders.infrastructure.http.dto;

import com.sevennstack.autostay.orders.domain.dto.OrderDetails;
import com.sevennstack.autostay.orders.domain.enums.OrderOrigin;
import com.sevennstack.autostay.orders.domain.enums.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Exposes order state, kitchen audit fields, charge association, and historical totals. */
public record OrderResponse(
        @Schema(example = "81") int id,
        @Schema(example = "15") int stayId,
        OrderOrigin origin,
        OrderStatus status,
        Instant orderedAt,
        Integer deliveredBy,
        Instant deliveredAt,
        Integer chargeId,
        List<OrderItemResponse> items,
        BigDecimal total) {
    /** Converts an order and its lines to the HTTP representation. */
    public static OrderResponse from(OrderDetails order) {
        List<OrderItemResponse> items = new ArrayList<>();
        for (var item : order.items()) {
            items.add(OrderItemResponse.from(item));
        }
        return new OrderResponse(order.id(), order.stayId(), order.origin(), order.status(),
                order.orderedAt(), order.deliveredBy(), order.deliveredAt(), order.chargeId(), items, order.total());
    }
}