package com.sevennstack.autostay.stays.domain.repository;

import com.sevennstack.autostay.stays.domain.dto.StayCheckoutTarget;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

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

    /** Locks a stay and loads its room, branch, and optional fulfilled reservation.
     *
     * @param stayId stay identifier
     * @return the locked stay context, if present
     */
    Optional<StayCheckoutTarget> findForCheckoutForUpdate(int stayId);

    /** Reads a stay's room, branch, and reservation without taking a write lock.
     *
     * @param stayId stay identifier
     * @return stay context, if present
     */
    Optional<StayCheckoutTarget> findForCheckout(int stayId);

    /** Completes an active stay with its server-generated checkout time and actor.
     *
     * @param stayId stay identifier
     * @param userId authenticated receptionist identifier
     * @param checkOutAt server-generated checkout instant
     * @return whether the active stay was completed
     */
    boolean completeCheckout(int stayId, int userId, Instant checkOutAt);
}