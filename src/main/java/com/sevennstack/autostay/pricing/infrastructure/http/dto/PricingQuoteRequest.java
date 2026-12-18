package com.sevennstack.autostay.pricing.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDateTime;

/** Defines the validated fields required to request a stay price quote.
 *
 * @param roomTypeId selected room type identifier
 * @param stayShiftId selected stay shift identifier
 * @param checkIn local check-in date and time
 * @param checkOut local check-out date and time
 */
public record PricingQuoteRequest(
        @NotNull @Positive @Schema(example = "1") Integer roomTypeId,
        @NotNull @Positive @Schema(example = "1") Integer stayShiftId,
        @NotNull @Schema(example = "2026-12-10T09:00:00") LocalDateTime checkIn,
        @NotNull @Schema(example = "2026-12-10T12:40:00") LocalDateTime checkOut
) {
}