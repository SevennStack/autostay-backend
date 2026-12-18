package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import jakarta.validation.constraints.NotNull;

public record RoomActiveRequest(@NotNull Boolean active) {
}
