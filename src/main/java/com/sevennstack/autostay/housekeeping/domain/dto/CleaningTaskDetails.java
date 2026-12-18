package com.sevennstack.autostay.housekeeping.domain.dto;

import com.sevennstack.autostay.housekeeping.domain.entity.CleaningTask;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;

public record CleaningTaskDetails(CleaningTask task, int branchId, String roomNumber, String roomType,
        RoomStatus roomStatus, String housekeeperName) {
}
