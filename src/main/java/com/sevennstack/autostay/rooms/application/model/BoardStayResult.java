package com.sevennstack.autostay.rooms.application.model;

import com.sevennstack.autostay.rooms.domain.enums.ShiftAlert;
import java.time.Instant;

/** Holds calculated stay data displayed by the room board.
 *
 * @param id stay identifier
 * @param plate privacy-safe vehicle plate
 * @param stayShiftCode configured stay-shift code
 * @param checkInAt check-in timestamp
 * @param scheduledEndAt expected check-out timestamp
 * @param remainingSeconds seconds until check-out
 * @param remainingMinutes rounded minutes until check-out
 * @param overdueSeconds seconds past expected check-out
 * @param alert stay shift alert
 */
public record BoardStayResult(int id, String plate, String stayShiftCode, Instant checkInAt, Instant scheduledEndAt,
        long remainingSeconds, long remainingMinutes, long overdueSeconds, ShiftAlert alert) {
}
