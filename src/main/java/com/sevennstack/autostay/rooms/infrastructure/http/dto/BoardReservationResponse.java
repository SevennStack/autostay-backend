package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.domain.dto.BoardReservationDetails;
import java.time.Instant;

public record BoardReservationResponse(int id, Instant expectedArrivalAt) {
    public static BoardReservationResponse from(BoardReservationDetails reservation) {
        return reservation == null ? null : new BoardReservationResponse(reservation.id(), reservation.expectedArrivalAt());
    }
}
