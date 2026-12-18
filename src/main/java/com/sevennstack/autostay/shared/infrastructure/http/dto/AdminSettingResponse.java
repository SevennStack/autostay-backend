package com.sevennstack.autostay.shared.infrastructure.http.dto;

import com.sevennstack.autostay.shared.application.model.AdminSetting;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** Exposes one rule of the global settings.
 *
 * @param key configuration key
 * @param value configured integer value
 * @param description Spanish help text for the rule; null when it has none
 * @param name Spanish label shown to administrators
 * @param group section of the settings screen that holds the rule
 * @param unit unit of the value (min, %, ...)
 * @param min lowest value an administrator may save
 * @param max highest value an administrator may save
 * @param reference business rule the setting comes from (RN-02, ...); null when it has none
 * @param active false when the rule was deactivated
 * @param system true for the rules the system reads: they cannot be deactivated or re-ranged
 */
public record AdminSettingResponse(String key, BigDecimal value,
        @Schema(description = "Spanish help text stored with the rule", nullable = true) String description,
        @Schema(example = "Tolerancia al vencer el turno") String name,
        @Schema(example = "Tiempo extra") String group,
        @Schema(example = "min") String unit,
        @Schema(example = "1") int min,
        @Schema(example = "60") int max,
        @Schema(example = "RN-02", nullable = true) String reference,
        boolean active,
        @Schema(description = "True for the rules the system reads; they cannot be deactivated or re-ranged")
        boolean system) {
    /** Converts an application setting into its HTTP representation.
     *
     * @param setting validated application setting
     * @return response payload
     */
    public static AdminSettingResponse from(AdminSetting setting) {
        return new AdminSettingResponse(setting.key(), setting.value(), setting.description(), setting.name(),
                setting.group(), setting.unit(), setting.min(), setting.max(), setting.reference(),
                setting.active(), setting.system());
    }
}
