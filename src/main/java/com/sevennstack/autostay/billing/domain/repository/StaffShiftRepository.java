package com.sevennstack.autostay.billing.domain.repository;

import com.sevennstack.autostay.billing.domain.dto.StaffShiftDetails;
import com.sevennstack.autostay.billing.domain.dto.StaffShiftSummary;
import java.time.LocalTime;
import java.util.List;

/** Defines persistence for the staff-shift catalog administered by the administrator. */
public interface StaffShiftRepository {
    /** Lists configured shifts with their active assigned staff, ordered by start time.
     *
     * @return configured shifts
     */
    List<StaffShiftSummary> findSummaries();

    /** Locks every configured shift so concurrent schedule changes are checked one at a time.
     *
     * @return configured shifts
     */
    List<StaffShiftDetails> lockAll();

    /** Replaces the schedule of one shift.
     *
     * @param id shift identifier
     * @param startTime new start time
     * @param endTime new end time
     */
    void updateTimes(int id, LocalTime startTime, LocalTime endTime);
}
