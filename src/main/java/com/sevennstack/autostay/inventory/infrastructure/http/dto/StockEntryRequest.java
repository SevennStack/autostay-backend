package com.sevennstack.autostay.inventory.infrastructure.http.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record StockEntryRequest(@NotNull @Positive Integer quantity, @Size(max = 200) String note) {
}
