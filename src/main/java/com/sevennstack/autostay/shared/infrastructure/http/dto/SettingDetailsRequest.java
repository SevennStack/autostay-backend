package com.sevennstack.autostay.shared.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Carries the editable fields of a rule; its value changes through the settings update, not here.
 *
 * @param name label shown to administrators
 * @param description optional help text
 * @param group section of the settings screen
 * @param unit unit of the value
 * @param min lowest allowed value
 * @param max highest allowed value
 */
public record SettingDetailsRequest(
        @NotBlank @Size(max = 100) @Schema(example = "Salida tardía permitida") String name,
        @Size(max = 255) @Schema(example = "Minutos extra que se permiten sin cobro.") String description,
        @NotBlank @Size(max = 60) @Schema(example = "Tiempo extra") String group,
        @NotBlank @Size(max = 20) @Schema(example = "min") String unit,
        @NotNull @Schema(example = "0") BigDecimal min,
        @NotNull @Schema(example = "60") BigDecimal max) {
}
