package com.sevennstack.autostay.reservations.infrastructure.http.dto;

import com.sevennstack.autostay.reservations.domain.dto.ReservationQuoteCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;

/** Defines the room, stay schedule, and expected arrival for a reservation quote.
 *
 * @param roomId selected room identifier
 * @param stayShiftId selected stay schedule identifier
 * @param expectedArrivalAt planned arrival timestamp
 */
public record ReservationQuoteRequest(
        @NotNull @Positive Integer roomId,
        @NotNull @Positive Integer stayShiftId,
        @NotNull Instant expectedArrivalAt
) {
    /** Converts validated HTTP values into the application command.
     *
     * @return typed reservation quote command
     */
    public ReservationQuoteCommand toCommand() {
        return new ReservationQuoteCommand(roomId, stayShiftId, expectedArrivalAt);
    }
}