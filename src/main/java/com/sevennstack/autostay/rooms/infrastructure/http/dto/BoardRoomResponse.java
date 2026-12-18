package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.application.model.BoardRoomResult;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import java.time.Instant;

public record BoardRoomResponse(int id, int branchId, String number, String garageNumber,
        String roomType, RoomStatus status, Instant statusSince, String maintenanceNote,
        BoardStayResponse stay, BoardReservationResponse reservation, String housekeeper,
        BoardCleaningResponse cleaning) {
    public static BoardRoomResponse from(BoardRoomResult result) {
        var room = result.room();
        return new BoardRoomResponse(room.id(), room.branchId(), room.number(), room.garageNumber(),
                room.roomType(), room.status(), room.statusSince(), room.maintenanceNote(), BoardStayResponse.from(result.stay()),
                BoardReservationResponse.from(result.reservation()),
                result.cleaning() == null ? null : result.cleaning().housekeeperName(), BoardCleaningResponse.from(result.cleaning()));
    }
}
