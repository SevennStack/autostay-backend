package com.sevennstack.autostay.pricing.domain.dto;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * Holds the stay details and configured values needed to calculate its price.
 *
 * @param checkIn local date and time when the stay begins
 * @param checkOut local date and time when the stay ends
 * @param shiftDuration configured length of the shift
 * @param shiftPrice configured price for the shift
 * @param overtimeHourlyRate configured overtime price per hour
 * @param gracePeriod time after the shift when no overtime is charged
 * @param overtimeInterval length of each overtime pricing interval
 * @param surchargeDays configured days when the surcharge applies
 * @param surchargeRate surcharge rate applied on configured days
 */
public record StayPricingInput(
        LocalDateTime checkIn,
        LocalDateTime checkOut,
        Duration shiftDuration,
        BigDecimal shiftPrice,
        BigDecimal overtimeHourlyRate,
        Duration gracePeriod,
        Duration overtimeInterval,
        Set<DayOfWeek> surchargeDays,
        BigDecimal surchargeRate
) {
    /**
     * Checks that the stay details and configured pricing values are valid.
     */
    public StayPricingInput {
        // Make sure every required value is present.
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
        if (gracePeriod == null) {
            throw new NullPointerException("gracePeriod must not be null");
        }
        if (overtimeInterval == null) {
            throw new NullPointerException("overtimeInterval must not be null");
        }
        if (surchargeDays == null) {
            throw new NullPointerException("surchargeDays must not be null");
        }
        if (surchargeRate == null) {
            throw new NullPointerException("surchargeRate must not be null");
        }

        // Make sure configured surcharge days are present, then keep a safe copy.
        for (DayOfWeek surchargeDay : surchargeDays) {
            if (surchargeDay == null) {
                throw new NullPointerException("surchargeDays must not contain null");
            }
        }
        surchargeDays = Set.copyOf(surchargeDays);

        // Make sure the stay ends after it begins.
        if (checkOut.isBefore(checkIn)) {
            throw new IllegalArgumentException("checkOut must not be before checkIn");
        }

        // Make sure the shift and overtime interval have a positive length.
        if (shiftDuration.isZero() || shiftDuration.isNegative()) {
            throw new IllegalArgumentException("shiftDuration must be positive");
        }
        if (gracePeriod.isNegative()) {
            throw new IllegalArgumentException("gracePeriod must not be negative");
        }
        if (overtimeInterval.isZero() || overtimeInterval.isNegative()) {
            throw new IllegalArgumentException("overtimeInterval must be positive");
        }

        // Make sure configured prices and surcharge are not negative.
        if (shiftPrice.signum() < 0 || overtimeHourlyRate.signum() < 0) {
            throw new IllegalArgumentException("Prices must not be negative");
        }
        if (surchargeRate.signum() < 0) {
            throw new IllegalArgumentException("surchargeRate must not be negative");
        }
    }
}
