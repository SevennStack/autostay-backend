package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public record CreateRoomRequest(
        @NotNull @Positive @Schema(example = "1") Integer branchId,
        @NotNull @Positive @Schema(example = "1") Integer roomTypeId,
        @NotNull @Pattern(regexp = "[A-Za-z0-9-]{1,10}") @Schema(example = "101") String number,
        @NotNull @Pattern(regexp = "[A-Za-z0-9-]{1,10}") @Schema(example = "G101") String garageNumber) {
}
