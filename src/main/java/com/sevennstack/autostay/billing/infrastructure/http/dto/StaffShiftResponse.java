package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.StaffShiftDetails;
import java.time.LocalTime;

/** Defines the HTTP representation of a configured staff shift.
 *
 * @param id database identifier
 * @param name shift code
 * @param startTime start time
 * @param endTime end time
 */
public record StaffShiftResponse(int id, String name, LocalTime startTime, LocalTime endTime) {
    /** Converts a configured shift into its HTTP representation.
     *
     * @param shift configured shift
     * @return response payload
     */
    public static StaffShiftResponse from(StaffShiftDetails shift) {
        return new StaffShiftResponse(shift.id(), shift.name(), shift.startTime(), shift.endTime());
    }
}