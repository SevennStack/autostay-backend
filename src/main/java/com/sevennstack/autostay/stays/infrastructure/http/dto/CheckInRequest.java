package com.sevennstack.autostay.stays.infrastructure.http.dto;

import com.sevennstack.autostay.stays.domain.dto.CheckInCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Defines the HTTP request for check-in.
 *
 * @param roomId selected available room
 * @param stayShiftId purchased stay shift
 * @param licensePlate optional customer plate
 * @param anonymousCode optional customer code
 */
public record CheckInRequest(
        @NotNull @Positive Integer roomId,
        @NotNull @Positive Integer stayShiftId,
        @Size(max = 10) String licensePlate,
        @Size(max = 12) String anonymousCode
) {
    /** Converts the transport request into the application command.
     *
     * @return typed check-in command
     */
    public CheckInCommand toCommand() {
        return new CheckInCommand(roomId, stayShiftId, licensePlate, anonymousCode);
    }
}