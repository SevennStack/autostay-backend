package com.sevennstack.autostay.orders.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Carries a category name for creation or renaming. */
public record CategoryNameRequest(
        @NotBlank @Size(max = 40) @Schema(example = "Bebidas") String name) {
}