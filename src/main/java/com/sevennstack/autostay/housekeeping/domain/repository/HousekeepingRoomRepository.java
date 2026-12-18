package com.sevennstack.autostay.housekeeping.domain.repository;

import com.sevennstack.autostay.housekeeping.domain.dto.HousekeepingListQuery;
import com.sevennstack.autostay.housekeeping.domain.dto.HousekeepingRoom;
import com.sevennstack.autostay.shared.domain.dto.PageResult;

public interface HousekeepingRoomRepository {
    PageResult<HousekeepingRoom> search(int branchId, HousekeepingListQuery query);
}
