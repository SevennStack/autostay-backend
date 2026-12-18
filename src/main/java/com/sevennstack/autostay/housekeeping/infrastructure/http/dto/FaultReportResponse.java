package com.sevennstack.autostay.housekeeping.infrastructure.http.dto;

import com.sevennstack.autostay.housekeeping.application.model.FaultReportResult;
import com.sevennstack.autostay.housekeeping.domain.enums.FaultPriority;
import com.sevennstack.autostay.housekeeping.domain.enums.FaultStatus;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import java.time.Instant;

public record FaultReportResponse(int id, int roomId, String roomNumber, RoomStatus roomStatus,
        int reportedBy, String reportedByName, Instant reportedAt, String description, FaultPriority priority,
        FaultStatus status, Integer resolvedBy, Instant resolvedAt, String resolutionNotes) {
    public static FaultReportResponse from(FaultReportResult report) {
        return new FaultReportResponse(report.id(), report.roomId(), report.roomNumber(), report.roomStatus(), report.reportedBy(),
                report.reportedByName(), report.reportedAt(), report.description(), report.priority(), report.status(),
                report.resolvedBy(), report.resolvedAt(), report.resolutionNotes());
    }
}
