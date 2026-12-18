package com.sevennstack.autostay.orders.infrastructure.http.dto;

import com.sevennstack.autostay.inventory.domain.dto.StockAlert;
import com.sevennstack.autostay.orders.application.model.KitchenOrderStatusResult;
import com.sevennstack.autostay.orders.domain.dto.OrderDetails;
import com.sevennstack.autostay.orders.domain.enums.OrderOrigin;
import com.sevennstack.autostay.orders.domain.enums.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Exposes order state, room, kitchen audit fields, charge association, and historical totals.
 *
 * @param roomNumber room assigned to the order's stay
 * @param lowStockAlerts unresolved stock alerts included after kitchen delivery
 */
public record OrderResponse(
        @Schema(example = "81") int id,
        @Schema(example = "15") int stayId,
        @Schema(example = "105", description = "Room assigned to the order's stay.") String roomNumber,
        OrderOrigin origin,
        OrderStatus status,
        Instant orderedAt,
        Integer deliveredBy,
        Instant deliveredAt,
        Integer chargeId,
        List<OrderItemResponse> items,
        BigDecimal total,
        @Schema(description = "Unresolved alerts for products in the order; populated on kitchen delivery.")
        List<LowStockAlertResponse> lowStockAlerts) {
    /** Converts an order and its lines to the HTTP representation.
     *
     * @param order order details
     * @return public order response
     */
    public static OrderResponse from(OrderDetails order) {
        return from(order, List.of());
    }

    /** Converts a kitchen transition result, including current stock alerts.
     *
     * @param result updated order and inventory alerts
     * @return public order response
     */
    public static OrderResponse from(KitchenOrderStatusResult result) {
        return from(result.order(), result.lowStockAlerts());
    }

    /** Builds a response while keeping alert data empty outside delivery transitions. */
    private static OrderResponse from(OrderDetails order, List<StockAlert> alerts) {
        List<OrderItemResponse> items = new ArrayList<>();
        for (var item : order.items()) {
            items.add(OrderItemResponse.from(item));
        }
        List<LowStockAlertResponse> lowStockAlerts = new ArrayList<>();
        for (StockAlert alert : alerts) {
            lowStockAlerts.add(LowStockAlertResponse.from(alert));
        }
        return new OrderResponse(order.id(), order.stayId(), order.roomNumber(), order.origin(), order.status(),
                order.orderedAt(), order.deliveredBy(), order.deliveredAt(), order.chargeId(), items,
                order.total(), lowStockAlerts);
    }
}