package com.sevennstack.autostay.housekeeping.domain.repository;

import com.sevennstack.autostay.housekeeping.domain.dto.CleaningTaskDetails;
import com.sevennstack.autostay.housekeeping.domain.dto.CleaningTaskQuery;
import com.sevennstack.autostay.housekeeping.domain.entity.CleaningTask;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.time.Instant;
import java.util.Optional;

public interface CleaningTaskRepository {
    Optional<CleaningTask> findById(int id, boolean lock);
    Optional<CleaningTask> findByStay(int stayId);
    Optional<Integer> oldestQueued(int branchId);
    CleaningTaskDetails details(int id);
    PageResult<CleaningTaskDetails> search(int branchId, Integer assigneeId, CleaningTaskQuery query,
            Instant todayStart, Instant tomorrowStart);
    void lockAssignmentScope(int branchId);
    boolean completedStayMatches(int stayId, int roomId);
    int create(int roomId, int stayId, Integer housekeeperId, Instant now);
    void save(CleaningTask task);
}
