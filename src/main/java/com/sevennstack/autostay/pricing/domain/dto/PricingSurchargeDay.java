package com.sevennstack.autostay.pricing.domain.dto;

import java.math.BigDecimal;

/** Represents the surcharge configured for one weekday.
 *
 * @param isoDay weekday numbered from 1 (Monday) to 7 (Sunday)
 * @param name weekday name
 * @param percentage surcharge percentage
 */
public record PricingSurchargeDay(int isoDay, String name, BigDecimal percentage) {
}