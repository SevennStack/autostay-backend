package com.sevennstack.autostay.inventory.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import java.math.BigDecimal;

public record StockAdjustmentRequest(
        @NotNull @Digits(integer = 10, fraction = 0) @Min(Integer.MIN_VALUE) @Max(Integer.MAX_VALUE)
        @Schema(type = "integer", format = "int32", description = "Signed, nonzero integer difference from the physical count; not a target balance", example = "-2") BigDecimal quantity,
        @NotBlank @Size(max = 200) String note) {
    public int quantityAsInt() { return quantity.intValueExact(); }
}
