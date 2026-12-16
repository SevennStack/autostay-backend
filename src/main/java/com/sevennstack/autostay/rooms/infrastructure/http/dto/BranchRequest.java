package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BranchRequest(
        @NotBlank @Size(max = 100) @Schema(example = "Sucursal Norte") String name,
        @NotBlank @Size(max = 200) @Schema(example = "Zona 2, Quetzaltenango") String address,
        @NotBlank @Size(max = 20) @Schema(example = "77000001") String phone) {
}
