package com.sevennstack.autostay.housekeeping.infrastructure.http.dto;

import com.sevennstack.autostay.housekeeping.domain.dto.HousekeepingRoom;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;

public record HousekeepingRoomResponse(int id, String number, String roomType, RoomStatus status) {
    public static HousekeepingRoomResponse from(HousekeepingRoom room) {
        return new HousekeepingRoomResponse(room.id(), room.number(), room.roomType(), room.status());
    }
}
