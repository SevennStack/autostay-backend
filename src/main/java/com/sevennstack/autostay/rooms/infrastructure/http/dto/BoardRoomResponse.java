package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.application.model.RoomResult;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record BoardRoomResponse(int id, int branchId, String number, String garageNumber,
        String roomType, RoomStatus status, Instant statusSince, String maintenanceNote,
        @Schema(description = "Reserved for stays integration; currently null") Object stay,
        @Schema(description = "Reserved for reservations integration; currently null") Object reservation,
        @Schema(description = "Reserved for housekeeping integration; currently null") String housekeeper) {
    public static BoardRoomResponse from(RoomResult room) {
        return new BoardRoomResponse(room.id(), room.branchId(), room.number(), room.garageNumber(),
                room.roomType(), room.status(), room.statusSince(), room.maintenanceNote(), null, null, null);
    }
}
