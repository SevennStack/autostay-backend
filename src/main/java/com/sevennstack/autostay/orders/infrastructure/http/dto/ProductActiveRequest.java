package com.sevennstack.autostay.orders.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Carries the requested product availability state. */
public record ProductActiveRequest(
        @NotNull @Schema(example = "true") Boolean active) {
}