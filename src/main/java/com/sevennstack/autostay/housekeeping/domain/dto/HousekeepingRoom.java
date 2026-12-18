package com.sevennstack.autostay.housekeeping.domain.dto;

import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;

public record HousekeepingRoom(int id, String number, String roomType, RoomStatus status) {
}
