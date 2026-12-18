package com.sevennstack.autostay.housekeeping.domain.dto;

import com.sevennstack.autostay.housekeeping.domain.enums.CleaningTaskStatus;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import java.util.Set;

public record CleaningTaskQuery(Set<CleaningTaskStatus> statuses, Integer housekeeperId, HousekeepingListQuery page) {
    public CleaningTaskQuery {
        statuses = statuses == null || statuses.isEmpty()
                ? Set.of(CleaningTaskStatus.PENDING, CleaningTaskStatus.ASSIGNED, CleaningTaskStatus.IN_PROGRESS, CleaningTaskStatus.COMPLETED)
                : Set.copyOf(statuses);
        if (page == null || (housekeeperId != null && housekeeperId <= 0)) throw new InvalidRequestException();
        page.requireSort(Set.of("id", "createdAt", "roomNumber", "status"));
    }
}
