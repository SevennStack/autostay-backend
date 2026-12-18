package com.sevennstack.autostay.orders.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Carries editable product catalog fields; prices are validated before persistence. */
public record ProductRequest(
        @NotNull @Positive @Schema(example = "1") Integer categoryId,
        @NotBlank @Size(max = 80) @Schema(example = "Agua pura") String name,
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 8, fraction = 2)
        @Schema(example = "12.50") BigDecimal price,
        @NotNull @Schema(example = "false") Boolean requiresKitchen) {
}