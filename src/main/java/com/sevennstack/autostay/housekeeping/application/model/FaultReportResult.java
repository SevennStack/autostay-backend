package com.sevennstack.autostay.housekeeping.application.model;

import com.sevennstack.autostay.housekeeping.domain.dto.FaultReportDetails;
import com.sevennstack.autostay.housekeeping.domain.enums.FaultPriority;
import com.sevennstack.autostay.housekeeping.domain.enums.FaultStatus;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import java.time.Instant;

public record FaultReportResult(int id, int roomId, String roomNumber, RoomStatus roomStatus,
        int reportedBy, String reportedByName, Instant reportedAt, String description, FaultPriority priority,
        FaultStatus status, Integer resolvedBy, Instant resolvedAt, String resolutionNotes) {
    public static FaultReportResult from(FaultReportDetails details) {
        var report = details.report();
        return new FaultReportResult(report.getId(), report.getRoomId(), details.roomNumber(), details.roomStatus(),
                report.getReportedBy(), details.reportedByName(), report.getReportedAt(), report.getDescription(),
                report.getPriority(), report.getStatus(), report.getResolvedBy(), report.getResolvedAt(), report.getResolutionNotes());
    }
}
