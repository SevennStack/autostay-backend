package com.sevennstack.autostay.housekeeping.infrastructure.http.dto;

import com.sevennstack.autostay.housekeeping.application.model.CleaningTaskResult;
import com.sevennstack.autostay.housekeeping.domain.enums.CleaningTaskStatus;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record CleaningTaskResponse(int id, int roomId, String roomNumber, String roomType, RoomStatus roomStatus,
        Integer stayId, Integer housekeeperId, String housekeeperName, Integer assignedBy,
        CleaningTaskStatus status, Instant createdAt, Instant assignedAt, Instant startedAt, Instant completedAt,
        BigDecimal durationMinutes, String notes) {
    public static CleaningTaskResponse from(CleaningTaskResult task) {
        return new CleaningTaskResponse(task.id(), task.roomId(), task.roomNumber(), task.roomType(), task.roomStatus(),
                task.stayId(), task.housekeeperId(), task.housekeeperName(), task.assignedBy(), task.status(),
                task.createdAt(), task.assignedAt(), task.startedAt(), task.completedAt(), task.durationMinutes(), task.notes());
    }
}
