package com.sevennstack.autostay.housekeeping.domain.entity;

import com.sevennstack.autostay.housekeeping.domain.enums.FaultPriority;
import com.sevennstack.autostay.housekeeping.domain.enums.FaultStatus;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class FaultReport {
    private final int id;
    private final int roomId;
    private final int reportedBy;
    private final Instant reportedAt;
    private final String description;
    private final FaultPriority priority;
    private FaultStatus status;
    private Integer resolvedBy;
    private Instant resolvedAt;
    private String resolutionNotes;

    public void updateStatus(FaultStatus next, int actorId, Instant now, String notes) {
        if (next == null || status == FaultStatus.RESOLVED || next == FaultStatus.OPEN || next == status) {
            throw new ConflictException("invalid_fault_status");
        }
        status = next;
        if (next == FaultStatus.RESOLVED) {
            resolvedBy = actorId;
            resolvedAt = now;
            resolutionNotes = notes;
        }
    }
}
