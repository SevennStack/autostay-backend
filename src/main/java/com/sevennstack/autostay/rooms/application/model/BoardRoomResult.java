package com.sevennstack.autostay.rooms.application.model;

import com.sevennstack.autostay.rooms.domain.dto.BoardCleaningDetails;
import com.sevennstack.autostay.rooms.domain.dto.BoardReservationDetails;

public record BoardRoomResult(RoomResult room, BoardStayResult stay,
        BoardReservationDetails reservation, BoardCleaningDetails cleaning) {
}
