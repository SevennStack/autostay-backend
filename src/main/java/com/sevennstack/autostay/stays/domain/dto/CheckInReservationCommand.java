package com.sevennstack.autostay.stays.domain.dto;

import java.time.Instant;

/** Supplies persisted reservation values to the stay module for linked check-in.
 *
 * @param reservationId reservation identifier
 * @param roomId reserved room identifier
 * @param customerId previously resolved customer identifier
 * @param stayShiftId selected stay schedule
 * @param checkInAt server timestamp authorized by the reservation use case
 */
public record CheckInReservationCommand(int reservationId, int roomId, int customerId,
        int stayShiftId, Instant checkInAt) {
}