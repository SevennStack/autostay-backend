package com.sevennstack.autostay.rooms.domain.dto;

public record BoardRoomDetails(int roomId, BoardStayDetails stay,
        BoardReservationDetails reservation, BoardCleaningDetails cleaning) {
}
