package com.sevennstack.autostay.billing.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.LocalTime;

/** Defines the HTTP request for replacing a staff shift's schedule.
 *
 * @param startTime new start time, in whole minutes
 * @param endTime new end time, in whole minutes; earlier than startTime when the shift crosses midnight
 */
public record StaffShiftTimesRequest(
        @NotNull @Schema(type = "string", format = "time", example = "06:00") LocalTime startTime,
        @NotNull @Schema(type = "string", format = "time", example = "14:00") LocalTime endTime
) {
}
