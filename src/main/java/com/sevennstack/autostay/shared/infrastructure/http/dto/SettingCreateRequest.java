package com.sevennstack.autostay.shared.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Carries the fields of a new rule. The numbers must be integers; the use case enforces the ranges.
 *
 * @param key identifier: lowercase letters, digits and underscore, 3 to 100 characters, starting with a letter
 * @param name label shown to administrators
 * @param description optional help text
 * @param group section of the settings screen
 * @param unit unit of the value
 * @param min lowest allowed value
 * @param max highest allowed value
 * @param value initial value, between min and max
 */
public record SettingCreateRequest(
        @NotNull @Pattern(regexp = "^[a-z][a-z0-9_]{2,99}$") @Schema(example = "late_checkout_minutes") String key,
        @NotBlank @Size(max = 100) @Schema(example = "Salida tardía permitida") String name,
        @Size(max = 255) @Schema(example = "Minutos extra que se permiten sin cobro.") String description,
        @NotBlank @Size(max = 60) @Schema(example = "Tiempo extra") String group,
        @NotBlank @Size(max = 20) @Schema(example = "min") String unit,
        @NotNull @Schema(example = "0") BigDecimal min,
        @NotNull @Schema(example = "60") BigDecimal max,
        @NotNull @Schema(example = "15") BigDecimal value) {
}
