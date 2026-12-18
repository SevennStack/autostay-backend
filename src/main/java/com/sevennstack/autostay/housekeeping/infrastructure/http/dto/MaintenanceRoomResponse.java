package com.sevennstack.autostay.housekeeping.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.application.model.RoomResult;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import java.time.Instant;

public record MaintenanceRoomResponse(int id, int branchId, int roomTypeId, String roomType, String number,
        String garageNumber, RoomStatus status, Instant statusSince, boolean active, String maintenanceNote) {
    public static MaintenanceRoomResponse from(RoomResult room) {
        return new MaintenanceRoomResponse(room.id(), room.branchId(), room.roomTypeId(), room.roomType(), room.number(),
                room.garageNumber(), room.status(), room.statusSince(), room.active(), room.maintenanceNote());
    }
}
