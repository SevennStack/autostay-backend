package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.application.model.RoomResult;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import java.time.Instant;

public record RoomResponse(int id, int branchId, int roomTypeId, String roomType, String number,
        String garageNumber, RoomStatus status, Instant statusSince, boolean active, String maintenanceNote) {
    public static RoomResponse from(RoomResult room) {
        return new RoomResponse(room.id(), room.branchId(), room.roomTypeId(), room.roomType(), room.number(),
                room.garageNumber(), room.status(), room.statusSince(), room.active(), room.maintenanceNote());
    }
}
