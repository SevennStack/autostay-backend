package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.application.model.BoardReservationResult;
import java.time.Instant;

/** Defines pending-reservation information returned by the room board.
 *
 * @param id reservation identifier
 * @param expectedArrivalAt agreed arrival timestamp
 * @param expiresAt deadline twenty minutes after the agreed arrival
 */
public record BoardReservationResponse(int id, Instant expectedArrivalAt, Instant expiresAt) {
    /** Converts a calculated reservation result into its HTTP representation.
     *
     * @param reservation pending reservation result, or null when absent
     * @return response payload, or null
     */
    public static BoardReservationResponse from(BoardReservationResult reservation) {
        if (reservation == null) {
            return null;
        }
        return new BoardReservationResponse(reservation.id(), reservation.expectedArrivalAt(),
                reservation.expiresAt());
    }
}
