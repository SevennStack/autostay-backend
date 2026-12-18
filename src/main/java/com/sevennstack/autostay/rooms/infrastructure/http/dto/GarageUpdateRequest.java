package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Editable garage fields; the code is fixed once registered. */
public record GarageUpdateRequest(@Size(max = 120) String description, @NotNull Boolean active) {
}
