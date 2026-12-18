package com.sevennstack.autostay.shared.application.model;

import java.math.BigDecimal;

/** Holds one validated numeric system setting for the administrative API.
 *
 * @param key known configuration key
 * @param value numeric value read from the database
 */
public record AdminSetting(String key, BigDecimal value) {
}