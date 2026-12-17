package com.sevennstack.autostay.rooms.domain.dto;

import java.time.Instant;

/** Holds the active-stay columns needed for a room-board entry.
 *
 * @param id stay identifier
 * @param maskedPlate privacy-safe vehicle plate
 * @param stayShiftCode configured stay-shift code
 * @param checkInAt check-in timestamp
 * @param scheduledEndAt expected check-out timestamp
 */
public record BoardStayDetails(int id, String maskedPlate, String stayShiftCode,
        Instant checkInAt, Instant scheduledEndAt) {
}
