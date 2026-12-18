package com.sevennstack.autostay.pricing.domain.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Holds the historical pricing references and scheduled end time for a new stay.
 *
 * @param rateId effective base-rate identifier
 * @param overtimeRateId effective overtime-rate identifier
 * @param surchargePercentage surcharge applied on the check-in weekday
 * @param scheduledEndAt calculated local date and time when the purchased shift ends
 */
public record StayCheckInConfiguration(
        int rateId,
        int overtimeRateId,
        BigDecimal surchargePercentage,
        LocalDateTime scheduledEndAt
) {
}