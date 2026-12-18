package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MaintenanceRequest(
        @NotBlank @Size(max = 200) @Schema(example = "Jacuzzi sin presión") String note) {
}
