package com.sevennstack.autostay.shared.infrastructure.http.dto;

import com.sevennstack.autostay.shared.application.model.AdminSetting;
import java.math.BigDecimal;

/** Exposes one validated numeric global setting.
 *
 * @param key known configuration key
 * @param value configured numeric value
 */
public record AdminSettingResponse(String key, BigDecimal value) {
    /** Converts an application setting into its HTTP representation.
     *
     * @param setting validated application setting
     * @return response payload
     */
    public static AdminSettingResponse from(AdminSetting setting) {
        return new AdminSettingResponse(setting.key(), setting.value());
    }
}