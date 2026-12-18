package com.sevennstack.autostay.housekeeping.infrastructure.http.dto;

import com.sevennstack.autostay.housekeeping.domain.dto.FaultReportQuery;
import com.sevennstack.autostay.housekeeping.domain.dto.HousekeepingListQuery;
import com.sevennstack.autostay.housekeeping.domain.enums.FaultPriority;
import com.sevennstack.autostay.housekeeping.domain.enums.FaultStatus;
import com.sevennstack.autostay.housekeeping.domain.enums.HousekeepingDirection;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record FaultReportListRequest(@Positive Integer roomId, FaultStatus status, FaultPriority priority,
        @Size(max = 100) String q, @Min(0) @Schema(defaultValue = "0") Integer page,
        @Min(1) @Max(100) @Schema(defaultValue = "20") Integer size,
        @Schema(defaultValue = "reportedAt", allowableValues = {"id", "reportedAt", "roomNumber", "status", "priority"}) String sort,
        @Schema(defaultValue = "DESC") HousekeepingDirection direction) {
    public FaultReportQuery toQuery() {
        return new FaultReportQuery(roomId, status, priority, new HousekeepingListQuery(q, page == null ? 0 : page,
                size == null ? 20 : size, sort == null ? "reportedAt" : sort, direction == null ? HousekeepingDirection.DESC : direction));
    }
}
