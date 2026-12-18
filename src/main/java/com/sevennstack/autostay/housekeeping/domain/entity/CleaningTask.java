package com.sevennstack.autostay.housekeeping.domain.entity;

import com.sevennstack.autostay.housekeeping.domain.enums.CleaningTaskStatus;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class CleaningTask {
    private final int id;
    private final int roomId;
    private final Integer stayId;
    private Integer housekeeperId;
    private Integer assignedBy;
    private final Instant createdAt;
    private Instant assignedAt;
    private Instant startedAt;
    private Instant completedAt;
    private CleaningTaskStatus status;
    private String notes;

    public void assign(int housekeeperId, int assignedBy, Instant now) {
        if (!status.isOpen()) throw new ConflictException("cleaning_task_already_completed");
        this.housekeeperId = housekeeperId;
        this.assignedBy = assignedBy;
        this.assignedAt = now;
        if (status == CleaningTaskStatus.PENDING) status = CleaningTaskStatus.ASSIGNED;
    }

    /** Assigns a queued task automatically; no manager is recorded as assigner. */
    public void assignFromQueue(int housekeeperId, Instant now) {
        if (status != CleaningTaskStatus.PENDING) throw new ConflictException("cleaning_task_already_assigned");
        this.housekeeperId = housekeeperId;
        this.assignedBy = null;
        this.assignedAt = now;
        status = CleaningTaskStatus.ASSIGNED;
    }

    public void start(Instant now) {
        if (status != CleaningTaskStatus.ASSIGNED) throw new ConflictException("cleaning_task_not_assigned");
        status = CleaningTaskStatus.IN_PROGRESS;
        startedAt = now;
    }

    public void complete(String notes, Instant now) {
        if (status != CleaningTaskStatus.IN_PROGRESS) throw new ConflictException("cleaning_task_not_started");
        if (now.isBefore(startedAt)) throw new ConflictException("invalid_cleaning_time");
        status = CleaningTaskStatus.COMPLETED;
        completedAt = now;
        this.notes = notes;
    }
}
