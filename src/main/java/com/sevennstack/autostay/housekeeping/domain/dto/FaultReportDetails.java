package com.sevennstack.autostay.housekeeping.domain.dto;

import com.sevennstack.autostay.housekeeping.domain.entity.FaultReport;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;

public record FaultReportDetails(FaultReport report, int branchId, String roomNumber,
        RoomStatus roomStatus, String reportedByName) {
}
