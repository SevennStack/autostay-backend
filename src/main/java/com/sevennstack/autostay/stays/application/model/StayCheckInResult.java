package com.sevennstack.autostay.stays.application.model;

import com.sevennstack.autostay.stays.domain.enums.StayStatus;
import java.math.BigDecimal;
import java.time.Instant;

/** Returns the stay and historical pricing snapshot created by check-in.
 *
 * @param stayId created stay identifier
 * @param roomId assigned room identifier
 * @param customerId resolved customer identifier
 * @param stayShiftId purchased stay shift
 * @param checkInAt server-generated check-in instant
 * @param scheduledEndAt scheduled end instant
 * @param rateId effective base-rate identifier
 * @param overtimeRateId effective overtime-rate identifier
 * @param surchargePercentage captured weekday surcharge
 * @param status initial stay status
 */
public record StayCheckInResult(int stayId, int roomId, int customerId, int stayShiftId,
        Instant checkInAt, Instant scheduledEndAt, int rateId, int overtimeRateId,
        BigDecimal surchargePercentage, StayStatus status) {
}