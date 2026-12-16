package com.sevennstack.autostay.pricing.domain.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Represents an hourly overtime rate and its effective date.
 *
 * @param roomTypeId identifier of the room type
 * @param hourlyAmount price per overtime hour
 * @param validFrom first date on which the rate applies
 */
public record PricingOvertimeRate(int roomTypeId, BigDecimal hourlyAmount, LocalDate validFrom) {
}