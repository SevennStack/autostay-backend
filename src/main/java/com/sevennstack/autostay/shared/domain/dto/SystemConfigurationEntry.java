package com.sevennstack.autostay.shared.domain.dto;

/** Represents one persisted global setting without interpreting its value.
 *
 * @param key unique configuration key
 * @param value stored text value
 */
public record SystemConfigurationEntry(String key, String value) {
}