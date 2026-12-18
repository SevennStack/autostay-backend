package com.sevennstack.autostay.stays.domain.dto;

/** Carries backend check-in selections and customer identifiers.
 *
 * @param roomId room selected for the stay
 * @param stayShiftId purchased stay shift
 * @param licensePlate optional customer license plate
 * @param anonymousCode optional customer code
 */
public record CheckInCommand(int roomId, int stayShiftId, String licensePlate, String anonymousCode) {
}