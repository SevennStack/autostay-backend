package com.sevennstack.autostay.pricing.domain.dto;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;

/** Holds stay details and configured values required for a price calculation.
 *
 * @param checkIn local date and time when the stay begins
 * @param checkOut local date and time when the stay ends
 * @param shiftDuration configured length of the shift
 * @param shiftPrice configured base price for the shift
 * @param overtimeHourlyRate configured overtime price per hour
 * @param surchargeRate surcharge percentage as a fractional multiplier
 * @param gracePeriod configured grace period before overtime is charged
 * @param overtimeInterval configured duration of each overtime interval
 */
public record StayPricingInput(
        LocalDateTime checkIn,
        LocalDateTime checkOut,
        Duration shiftDuration,
        BigDecimal shiftPrice,
        BigDecimal overtimeHourlyRate,
        BigDecimal surchargeRate,
        Duration gracePeriod,
        Duration overtimeInterval
) {
    /** Validates the stay details and configured pricing values. */
    public StayPricingInput {
        // Require every value used by the calculation.
        if (checkIn == null) {
            throw new NullPointerException("checkIn must not be null");
        }
        if (checkOut == null) {
            throw new NullPointerException("checkOut must not be null");
        }
        if (shiftDuration == null) {
            throw new NullPointerException("shiftDuration must not be null");
        }
        if (shiftPrice == null) {
            throw new NullPointerException("shiftPrice must not be null");
        }
        if (overtimeHourlyRate == null) {
            throw new NullPointerException("overtimeHourlyRate must not be null");
        }
        if (surchargeRate == null) {
            throw new NullPointerException("surchargeRate must not be null");
        }
        if (gracePeriod == null) {
            throw new NullPointerException("gracePeriod must not be null");
        }
        if (overtimeInterval == null) {
            throw new NullPointerException("overtimeInterval must not be null");
        }

        // Reject invalid time ranges and non-positive shift durations.
        if (checkOut.isBefore(checkIn)) {
            throw new IllegalArgumentException("checkOut must not be before checkIn");
        }

        if (shiftDuration.isZero() || shiftDuration.isNegative()) {
            throw new IllegalArgumentException("shiftDuration must be positive");
        }
        if (overtimeInterval.isZero() || overtimeInterval.isNegative()) {
            throw new IllegalArgumentException("overtimeInterval must be positive");
        }
        if (gracePeriod.isNegative()) {
            throw new IllegalArgumentException("gracePeriod must not be negative");
        }

        // Prices and surcharges cannot be negative.
        if (shiftPrice.signum() < 0 || overtimeHourlyRate.signum() < 0) {
            throw new IllegalArgumentException("Prices must not be negative");
        }
        if (surchargeRate.signum() < 0) {
            throw new IllegalArgumentException("surchargeRate must not be negative");
        }
    }
}
