package com.sevennstack.autostay.billing.domain.dto;

import java.time.LocalTime;

/** Holds a configured staff shift with the number of active employees assigned to it.
 *
 * @param id database identifier
 * @param name shift code
 * @param startTime start of the staff shift
 * @param endTime end of the staff shift
 * @param assignedStaff active users assigned to the shift
 */
public record StaffShiftSummary(int id, String name, LocalTime startTime, LocalTime endTime, int assignedStaff) {
}
