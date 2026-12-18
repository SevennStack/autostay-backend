package com.sevennstack.autostay.housekeeping.domain.dto;

import com.sevennstack.autostay.housekeeping.domain.enums.FaultPriority;
import com.sevennstack.autostay.housekeeping.domain.enums.FaultStatus;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import java.util.Set;

public record FaultReportQuery(Integer roomId, FaultStatus status, FaultPriority priority, HousekeepingListQuery page) {
    public FaultReportQuery {
        if (page == null || (roomId != null && roomId <= 0)) throw new InvalidRequestException();
        page.requireSort(Set.of("id", "reportedAt", "roomNumber", "status", "priority"));
    }
}
