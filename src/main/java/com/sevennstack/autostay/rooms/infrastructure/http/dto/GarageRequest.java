package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** New catalog garage: branch, unique code and optional description. */
public record GarageRequest(@NotNull @Positive Integer branchId,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9-]{1,10}") String code,
        @Size(max = 120) String description) {
}
