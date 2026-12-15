package com.sevennstack.autostay.pricing.domain.dto;

import java.math.BigDecimal;
import java.time.Duration;

/** Holds the configured values required to quote a stay.
 *
 * @param shiftDuration length of the selected shift
 * @param shiftPrice base price of the selected shift
 * @param overtimeHourlyRate price per overtime hour
 * @param surchargePercentage surcharge percentage for the check-in weekday
 */
public record StayPricingConfiguration(
        Duration shiftDuration,
        BigDecimal shiftPrice,
        BigDecimal overtimeHourlyRate,
        BigDecimal surchargePercentage
) {
}