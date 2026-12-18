package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.domain.dto.Garage;

/** Catalog garage and the active room that uses it, if any. */
public record GarageResponse(int id, int branchId, String code, String description, boolean active, Integer roomId,
        String roomNumber) {
    public static GarageResponse from(Garage garage) {
        return new GarageResponse(garage.id(), garage.branchId(), garage.code(), garage.description(), garage.active(),
                garage.roomId(), garage.roomNumber());
    }
}
