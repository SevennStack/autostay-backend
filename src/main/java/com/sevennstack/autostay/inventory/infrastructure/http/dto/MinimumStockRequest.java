package com.sevennstack.autostay.inventory.infrastructure.http.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record MinimumStockRequest(@NotNull @Min(0) Integer minimumStock) {
}
