package com.sevennstack.autostay.stays.infrastructure.http.dto;

import com.sevennstack.autostay.stays.application.model.StayCheckInResult;
import com.sevennstack.autostay.stays.domain.enums.StayStatus;
import java.math.BigDecimal;
import java.time.Instant;

/** Defines the HTTP response returned after successful check-in.
 *
 * @param stayId created stay identifier
 * @param roomId assigned room identifier
 * @param customerId resolved customer identifier
 * @param stayShiftId purchased stay shift
 * @param checkInAt server-generated check-in time
 * @param scheduledEndAt scheduled shift end
 * @param rateId effective base-rate identifier
 * @param overtimeRateId effective overtime-rate identifier
 * @param surchargePercentage captured surcharge
 * @param status initial stay status
 */
public record CheckInResponse(int stayId, int roomId, int customerId, int stayShiftId,
        Instant checkInAt, Instant scheduledEndAt, int rateId, int overtimeRateId,
        BigDecimal surchargePercentage, StayStatus status) {
    /** Converts the application result into its HTTP representation.
     *
     * @param result completed check-in result
     * @return response payload
     */
    public static CheckInResponse from(StayCheckInResult result) {
        return new CheckInResponse(result.stayId(), result.roomId(), result.customerId(), result.stayShiftId(),
                result.checkInAt(), result.scheduledEndAt(), result.rateId(), result.overtimeRateId(),
                result.surchargePercentage(), result.status());
    }
}