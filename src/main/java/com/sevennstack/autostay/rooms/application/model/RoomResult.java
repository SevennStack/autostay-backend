package com.sevennstack.autostay.rooms.application.model;

import com.sevennstack.autostay.rooms.domain.entity.Room;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import java.time.Instant;

public record RoomResult(int id, int branchId, int roomTypeId, String roomType,
        String number, String garageNumber, RoomStatus status, Instant statusSince,
        boolean active, String maintenanceNote) {
    public static RoomResult from(Room room, String roomType) {
        return new RoomResult(room.getId(), room.getBranchId(), room.getRoomTypeId(), roomType,
                room.getNumber(), room.getGarageNumber(), room.getStatus(), room.getStatusSince(),
                room.isActive(), room.getMaintenanceNote());
    }
}
