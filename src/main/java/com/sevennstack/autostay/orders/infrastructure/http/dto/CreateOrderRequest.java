package com.sevennstack.autostay.orders.infrastructure.http.dto;

import com.sevennstack.autostay.orders.domain.dto.OrderCommand;
import com.sevennstack.autostay.orders.domain.dto.OrderItemCommand;
import com.sevennstack.autostay.orders.domain.enums.OrderOrigin;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.ArrayList;
import java.util.List;

/** Carries an order request; item prices are resolved from the backend catalog. */
public record CreateOrderRequest(
        @NotNull @Positive @Schema(example = "15") Integer stayId,
        @NotNull @Schema(example = "RECEPTION") OrderOrigin origin,
        @NotEmpty @Valid List<OrderItemRequest> items) {
    /** Converts validated request fields into the typed order command. */
    public OrderCommand toCommand() {
        List<OrderItemCommand> commands = new ArrayList<>();
        for (OrderItemRequest item : items) {
            commands.add(item.toCommand());
        }
        return new OrderCommand(stayId, origin, commands);
    }
}