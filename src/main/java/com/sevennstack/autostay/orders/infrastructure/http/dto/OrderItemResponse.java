package com.sevennstack.autostay.orders.infrastructure.http.dto;

import com.sevennstack.autostay.orders.domain.dto.OrderItemDetails;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** Exposes an order line with the price captured when the order was placed. */
public record OrderItemResponse(
        @Schema(example = "42") int id,
        @Schema(example = "2") int productId,
        @Schema(example = "Agua pura") String productName,
        @Schema(example = "1") int quantity,
        @Schema(example = "12.50") BigDecimal unitPrice,
        @Schema(example = "12.50") BigDecimal subtotal) {
    /** Converts a persisted order item to its HTTP representation. */
    public static OrderItemResponse from(OrderItemDetails item) {
        return new OrderItemResponse(item.id(), item.productId(), item.productName(),
                item.quantity(), item.unitPrice(), item.subtotal());
    }
}