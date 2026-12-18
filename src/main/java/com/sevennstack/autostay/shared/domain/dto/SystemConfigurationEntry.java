package com.sevennstack.autostay.shared.domain.dto;

/** Represents one persisted global setting, a manageable rule, without interpreting its value.
 *
 * @param key unique configuration key
 * @param value stored text value
 * @param description Spanish help text stored with the rule, or {@code null} when it has none
 * @param name Spanish label shown to administrators
 * @param group section of the settings screen that holds the rule
 * @param unit unit of the value (min, %, ...)
 * @param min lowest value an administrator may save
 * @param max highest value an administrator may save
 * @param reference business rule the setting comes from (RN-02, ...), or {@code null}
 * @param active {@code false} when an administrator deactivated the rule
 */
public record SystemConfigurationEntry(String key, String value, String description, String name,
        String group, String unit, Integer min, Integer max, String reference, boolean active) {
}
