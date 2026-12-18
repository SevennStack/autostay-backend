package com.sevennstack.autostay.housekeeping.application.model;

import com.sevennstack.autostay.housekeeping.domain.dto.CleaningTaskDetails;
import com.sevennstack.autostay.housekeeping.domain.enums.CleaningTaskStatus;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;

public record CleaningTaskResult(int id, int roomId, String roomNumber, String roomType, RoomStatus roomStatus,
        Integer stayId, Integer housekeeperId, String housekeeperName, Integer assignedBy,
        CleaningTaskStatus status, Instant createdAt, Instant assignedAt, Instant startedAt, Instant completedAt,
        BigDecimal durationMinutes, String notes) {
    public static CleaningTaskResult from(CleaningTaskDetails details) {
        var task = details.task();
        BigDecimal minutes = task.getCompletedAt() == null || task.getStartedAt() == null ? null
                : BigDecimal.valueOf(Duration.between(task.getStartedAt(), task.getCompletedAt()).toMillis())
                    .divide(BigDecimal.valueOf(60_000), 2, RoundingMode.HALF_UP);
        return new CleaningTaskResult(task.getId(), task.getRoomId(), details.roomNumber(), details.roomType(),
                details.roomStatus(), task.getStayId(), task.getHousekeeperId(), details.housekeeperName(), task.getAssignedBy(),
                task.getStatus(), task.getCreatedAt(), task.getAssignedAt(), task.getStartedAt(), task.getCompletedAt(), minutes, task.getNotes());
    }
}
