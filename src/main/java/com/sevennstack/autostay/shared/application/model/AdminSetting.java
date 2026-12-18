package com.sevennstack.autostay.shared.application.model;

import java.math.BigDecimal;

/** Holds one validated rule of the administrative settings API.
 *
 * @param key configuration key
 * @param value integer value read from the database
 * @param description Spanish help text for the rule, or {@code null} when it has none
 * @param name Spanish label shown to administrators
 * @param group section of the settings screen that holds the rule
 * @param unit unit of the value (min, %, ...)
 * @param min lowest value an administrator may save
 * @param max highest value an administrator may save
 * @param reference business rule the setting comes from (RN-02, ...), or {@code null}
 * @param active {@code false} when the rule was deactivated
 * @param system {@code true} for the rules the system reads, which cannot be deactivated or re-ranged
 */
public record AdminSetting(String key, BigDecimal value, String description, String name, String group,
        String unit, int min, int max, String reference, boolean active, boolean system) {
}
