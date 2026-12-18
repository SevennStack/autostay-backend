package com.sevennstack.autostay.billing.application.usecase;

import com.sevennstack.autostay.billing.domain.dto.StaffShiftDetails;
import com.sevennstack.autostay.billing.domain.dto.StaffShiftSummary;
import com.sevennstack.autostay.billing.domain.repository.StaffShiftRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.service.AuditUserContext;
import java.time.LocalTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lets the administrator review the staff shifts and adjust their schedules. */
@Service
@Transactional(readOnly = true)
public class StaffShiftUseCase {
    private static final int MINUTES_PER_DAY = 24 * 60;

    private final StaffShiftRepository staffShiftRepository;
    private final AuditUserContext auditUserContext;

    /** Creates the staff-shift administration use case.
     *
     * @param staffShiftRepository persistence contract
     * @param auditUserContext transaction-local audit actor context
     */
    public StaffShiftUseCase(StaffShiftRepository staffShiftRepository, AuditUserContext auditUserContext) {
        this.staffShiftRepository = staffShiftRepository;
        this.auditUserContext = auditUserContext;
    }

    /** Lists the configured shifts with their assigned staff.
     *
     * @param actor authenticated administrator
     * @return configured shifts ordered by start time
     */
    public List<StaffShiftSummary> list(AuthenticatedUser actor) {
        requireAdministrator(actor);
        return staffShiftRepository.findSummaries();
    }

    /** Replaces one shift's schedule. A shift may cross midnight but cannot overlap another shift.
     *
     * @param actor authenticated administrator
     * @param id shift identifier
     * @param startTime new start time
     * @param endTime new end time
     * @return all shifts after the change
     */
    @Transactional
    public List<StaffShiftSummary> updateTimes(AuthenticatedUser actor, int id, LocalTime startTime, LocalTime endTime) {
        requireAdministrator(actor);
        if (id <= 0 || startTime == null || endTime == null || startTime.equals(endTime)
                || startTime.getSecond() != 0 || endTime.getSecond() != 0
                || startTime.getNano() != 0 || endTime.getNano() != 0) {
            throw new InvalidRequestException();
        }

        List<StaffShiftDetails> shifts = staffShiftRepository.lockAll();
        if (shifts.stream().noneMatch(shift -> shift.id() == id)) {
            throw new ResourceNotFoundException("staff_shift_not_found");
        }
        for (StaffShiftDetails other : shifts) {
            if (other.id() != id && overlaps(startTime, endTime, other.startTime(), other.endTime())) {
                throw new ConflictException("staff_shift_overlap");
            }
        }

        auditUserContext.setCurrentUser(actor.userId());
        staffShiftRepository.updateTimes(id, startTime, endTime);
        return staffShiftRepository.findSummaries();
    }

    /** Checks whether two daily schedules share any minute; either one may cross midnight. */
    private static boolean overlaps(LocalTime startA, LocalTime endA, LocalTime startB, LocalTime endB) {
        for (int[] a : segments(startA, endA)) {
            for (int[] b : segments(startB, endB)) {
                if (a[0] < b[1] && b[0] < a[1]) return true;
            }
        }
        return false;
    }

    /** Splits a daily schedule into minute ranges [start, end) within one day. */
    private static int[][] segments(LocalTime start, LocalTime end) {
        int from = start.getHour() * 60 + start.getMinute();
        int to = end.getHour() * 60 + end.getMinute();
        return from < to ? new int[][] {{from, to}} : new int[][] {{from, MINUTES_PER_DAY}, {0, to}};
    }

    private void requireAdministrator(AuthenticatedUser actor) {
        if (actor == null || actor.role() != Role.ADMINISTRATOR) throw new ForbiddenException();
    }
}
