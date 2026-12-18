package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Holds the active stay and its historical price references for billing.
 *
 * @param stayId stay identifier
 * @param customerId customer associated with the stay
 * @param branchId branch where the stay takes place
 * @param status current stay status
 * @param checkInAt recorded check-in instant
 * @param scheduledEndAt recorded end of the purchased shift
 * @param stayShiftId purchased shift identifier
 * @param roomTypeId current room type identifier
 * @param rateRoomTypeId room type referenced by the historical base rate
 * @param rateStayShiftId shift referenced by the historical base rate
 * @param overtimeRoomTypeId room type referenced by the historical overtime rate
 * @param shiftPrice historical base shift price
 * @param overtimeHourlyRate historical overtime hourly rate
 * @param surchargePercentage surcharge percentage captured at check-in
 * @param roomNumber number of the room occupied by the stay
 * @param roomTypeName historical room-type display name
 * @param stayShiftCode configured stay-shift code
 * @param stayShiftName configured stay-shift display name
 * @param plate customer's vehicle plate, when available
 * @param anonymousCode customer's anonymous identifier, when available
 */
public record ChargeStayContext(
        int stayId,
        int customerId,
        int branchId,
        String status,
        Instant checkInAt,
        Instant scheduledEndAt,
        int stayShiftId,
        int roomTypeId,
        int rateRoomTypeId,
        int rateStayShiftId,
        int overtimeRoomTypeId,
        BigDecimal shiftPrice,
        BigDecimal overtimeHourlyRate,
        BigDecimal surchargePercentage,
        String roomNumber,
        String roomTypeName,
        String stayShiftCode,
        String stayShiftName,
        String plate,
        String anonymousCode
) {
}