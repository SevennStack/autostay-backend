package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.application.model.BoardStayResult;
import com.sevennstack.autostay.rooms.domain.enums.ShiftAlert;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Defines active-stay information returned by the room board.
 *
 * @param id stay identifier
 * @param plate privacy-safe vehicle plate
 * @param stayShiftCode legacy stay-shift property
 * @param shiftCode stay-shift code expected by the board client
 * @param checkInAt check-in timestamp
 * @param scheduledEndAt legacy expected check-out property
 * @param expectedCheckOutAt expected check-out timestamp
 * @param remainingSeconds seconds until check-out
 * @param remainingMinutes rounded minutes until check-out
 * @param overdueSeconds seconds past expected check-out
 * @param alert legacy alert property
 * @param shiftAlert stay alert expected by the board client
 */
public record BoardStayResponse(int id, String plate, String stayShiftCode,
        @Schema(description = "Alias for stayShiftCode") String shiftCode,
        Instant checkInAt, Instant scheduledEndAt,
        @Schema(description = "Alias for scheduledEndAt") Instant expectedCheckOutAt,
        long remainingSeconds, long remainingMinutes, long overdueSeconds, ShiftAlert alert,
        @Schema(description = "Alias for alert") ShiftAlert shiftAlert) {
    /** Converts a calculated stay result into its HTTP representation.
     *
     * @param stay calculated stay data, or null when no stay is active
     * @return response payload, or null
     */
    public static BoardStayResponse from(BoardStayResult stay) {
        if (stay == null) {
            return null;
        }
        return new BoardStayResponse(stay.id(), stay.plate(), stay.stayShiftCode(), stay.stayShiftCode(),
                stay.checkInAt(), stay.scheduledEndAt(), stay.scheduledEndAt(), stay.remainingSeconds(),
                stay.remainingMinutes(), stay.overdueSeconds(), stay.alert(), stay.alert());
    }
}
