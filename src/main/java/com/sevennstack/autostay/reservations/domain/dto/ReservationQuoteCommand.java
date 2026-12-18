package com.sevennstack.autostay.reservations.domain.dto;

import java.time.Instant;

/** Contains the room, stay schedule, and arrival time needed for a read-only reservation quote.
 *
 * @param roomId selected room
 * @param stayShiftId selected stay schedule
 * @param expectedArrivalAt planned arrival timestamp
 */
public record ReservationQuoteCommand(int roomId, int stayShiftId, Instant expectedArrivalAt) {
}