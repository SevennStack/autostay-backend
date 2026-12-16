package com.sevennstack.autostay.pricing.domain.dto;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalTime;

/** Holds the configured values required to quote a stay.
 *
 * @param shiftDuration length of the selected shift
 * @param shiftPrice base price of the selected shift
 * @param overtimeHourlyRate price per overtime hour
 * @param surchargePercentage surcharge percentage for the check-in weekday
 * @param startTime beginning of the configured schedule, or null for a duration-based shift
 * @param endTime closing time of the configured schedule, or null for a duration-based shift
 */
public record StayPricingConfiguration(
        Duration shiftDuration,
        BigDecimal shiftPrice,
        BigDecimal overtimeHourlyRate,
        BigDecimal surchargePercentage,
        LocalTime startTime,
        LocalTime endTime
) {
}
