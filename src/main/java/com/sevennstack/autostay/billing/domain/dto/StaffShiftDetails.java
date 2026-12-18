package com.sevennstack.autostay.billing.domain.dto;

import java.time.LocalTime;

/** Holds a configured staff shift used to open a cash register.
 *
 * @param id database identifier
 * @param name shift code
 * @param startTime start of the staff shift
 * @param endTime end of the staff shift
 */
public record StaffShiftDetails(int id, String name, LocalTime startTime, LocalTime endTime) {
}