package com.sevennstack.autostay.orders.infrastructure.http.dto;

import com.sevennstack.autostay.orders.domain.dto.OrderItemCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Carries a product and quantity without accepting a client-supplied price. */
public record OrderItemRequest(
        @NotNull @Positive @Schema(example = "2") Integer productId,
        @NotNull @Positive @Schema(example = "1") Integer quantity) {
    /** Converts validated HTTP values to the application command. */
    public OrderItemCommand toCommand() {
        return new OrderItemCommand(productId, quantity);
    }
}