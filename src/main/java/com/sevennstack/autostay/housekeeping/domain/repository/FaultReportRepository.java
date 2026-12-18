package com.sevennstack.autostay.housekeeping.domain.repository;

import com.sevennstack.autostay.housekeeping.domain.dto.FaultReportDetails;
import com.sevennstack.autostay.housekeeping.domain.dto.FaultReportQuery;
import com.sevennstack.autostay.housekeeping.domain.entity.FaultReport;
import com.sevennstack.autostay.housekeeping.domain.enums.FaultPriority;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.time.Instant;
import java.util.Optional;

public interface FaultReportRepository {
    Optional<FaultReport> findById(int id, boolean lock);
    FaultReportDetails details(int id);
    PageResult<FaultReportDetails> search(int branchId, Integer reporterId, FaultReportQuery query);
    boolean hasUnresolved(int roomId);
    int create(int roomId, int reportedBy, String description, FaultPriority priority, Instant now);
    void save(FaultReport report);
    void resolveForRoom(int roomId, int resolvedBy, Instant now);
}
