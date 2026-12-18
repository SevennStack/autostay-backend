package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.StaffShiftSummary;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalTime;

/** Defines the HTTP representation of a staff shift in the administrator's catalog.
 *
 * @param id database identifier
 * @param name shift code
 * @param startTime start time
 * @param endTime end time; earlier than startTime when the shift crosses midnight
 * @param assignedStaff active users assigned to the shift
 */
public record AdminStaffShiftResponse(int id,
        @Schema(allowableValues = {"MORNING", "AFTERNOON", "NIGHT"}) String name,
        @Schema(type = "string", format = "time", example = "06:00:00") LocalTime startTime,
        @Schema(type = "string", format = "time", example = "14:00:00") LocalTime endTime,
        int assignedStaff) {
    /** Converts a configured shift into its HTTP representation.
     *
     * @param shift configured shift
     * @return response payload
     */
    public static AdminStaffShiftResponse from(StaffShiftSummary shift) {
        return new AdminStaffShiftResponse(shift.id(), shift.name(), shift.startTime(), shift.endTime(),
                shift.assignedStaff());
    }
}
