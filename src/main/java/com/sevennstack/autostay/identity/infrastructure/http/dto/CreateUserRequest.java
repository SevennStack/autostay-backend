package com.sevennstack.autostay.identity.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
        @NotBlank @Size(max = 150) @Schema(example = "Ana López") String fullName,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9]{4,20}") @Schema(example = "analopez") String username,
        @NotBlank @Size(min = 8, max = 72)
        @Schema(description = "At least 8 characters, at most 72 UTF-8 bytes", format = "password",
                accessMode = Schema.AccessMode.WRITE_ONLY) String password,
        @NotBlank @Pattern(regexp = "Administrador|Gerente|Recepcionista|Camarera|Cocina")
        @Schema(allowableValues = {"Administrador", "Gerente", "Recepcionista", "Camarera", "Cocina"}, example = "Recepcionista") String role,
        @Positive @Schema(description = "Optional existing branch ID", example = "1") Integer branchId,
        @Positive @Schema(description = "Optional existing staff shift ID; only for Recepcionista, Camarera and Cocina",
                example = "1") Integer staffShiftId) {
    @Override
    public String toString() {
        return "CreateUserRequest[username=" + username + ", password=<redacted>]";
    }
}
