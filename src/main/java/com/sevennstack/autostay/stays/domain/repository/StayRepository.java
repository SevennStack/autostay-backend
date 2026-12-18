package com.sevennstack.autostay.stays.domain.repository;

import java.math.BigDecimal;
import java.time.Instant;

/** Defines persistence operations for stays. */
public interface StayRepository {
    /** Creates a stay with its check-in time and historical pricing references.
     *
     * @param roomId occupied room identifier
     * @param customerId resolved customer identifier
     * @param stayShiftId purchased stay shift
     * @param reservationId reservation being fulfilled, or null for a direct check-in
     * @param checkInUserId authenticated receptionist identifier
     * @param checkInAt server-generated check-in instant
     * @param scheduledEndAt scheduled end instant
     * @param rateId effective base-rate identifier
     * @param overtimeRateId effective overtime-rate identifier
     * @param surchargePercentage surcharge captured at check-in
     * @return created stay identifier
     */
    int create(int roomId, int customerId, int stayShiftId, Integer reservationId, int checkInUserId,
            Instant checkInAt, Instant scheduledEndAt, int rateId, int overtimeRateId,
            BigDecimal surchargePercentage);
}