package com.sevennstack.autostay.orders.infrastructure.http.dto;

import com.sevennstack.autostay.orders.domain.enums.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Carries a requested next kitchen status; actor and delivery time come from the backend. */
public record KitchenOrderStatusRequest(
        @NotNull @Schema(example = "PREPARING") OrderStatus status) {
}