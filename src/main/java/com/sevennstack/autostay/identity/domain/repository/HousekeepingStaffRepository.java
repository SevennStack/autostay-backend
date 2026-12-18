package com.sevennstack.autostay.identity.domain.repository;

import com.sevennstack.autostay.identity.domain.dto.HousekeeperDetails;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.util.Optional;

public interface HousekeepingStaffRepository {
    Optional<HousekeeperDetails> findActiveForShare(int branchId, int userId);
    Optional<HousekeeperDetails> leastLoadedForShare(int branchId);
    Optional<HousekeeperDetails> freeForShare(int branchId);
    PageResult<HousekeeperDetails> search(int branchId, String q, int page, int size, String sort, boolean ascending);
}
