package com.sevennstack.autostay.pricing.domain.dto;

import java.math.BigDecimal;

/**
 * Describes the shift price, overtime charge, and final stay price.
 *
 * @param appliedShiftPrice shift price after any weekend surcharge
 * @param appliedOvertimeHourlyRate hourly overtime rate after any weekend surcharge
 * @param overtimeIntervals number of overtime intervals charged
 * @param overtimeCharge total price for the overtime intervals
 * @param totalPrice shift price plus the overtime charge
 * @param weekendSurchargeApplied whether the weekend surcharge was applied
 */
public record StayPriceBreakdown(
        BigDecimal appliedShiftPrice,
        BigDecimal appliedOvertimeHourlyRate,
        long overtimeIntervals,
        BigDecimal overtimeCharge,
        BigDecimal totalPrice,
        boolean weekendSurchargeApplied
) {
}
