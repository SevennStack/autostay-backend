package com.sevennstack.autostay.rooms.application.model;

import com.sevennstack.autostay.rooms.domain.dto.BoardCleaningDetails;

/** Combines room data and operational projections for one board entry. */
public record BoardRoomResult(RoomResult room, BoardStayResult stay,
        BoardReservationResult reservation, BoardCleaningDetails cleaning) {
}
