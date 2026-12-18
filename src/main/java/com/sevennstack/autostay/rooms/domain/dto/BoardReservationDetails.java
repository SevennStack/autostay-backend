package com.sevennstack.autostay.rooms.domain.dto;

import java.time.Instant;

public record BoardReservationDetails(int id, Instant expectedArrivalAt) {
}
