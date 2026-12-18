package com.sevennstack.autostay.housekeeping.infrastructure.http.dto;

import com.sevennstack.autostay.identity.domain.dto.HousekeeperDetails;

public record HousekeeperResponse(int id, String fullName, long openTasks) {
    public static HousekeeperResponse from(HousekeeperDetails housekeeper) {
        return new HousekeeperResponse(housekeeper.id(), housekeeper.fullName(), housekeeper.openTasks());
    }
}
