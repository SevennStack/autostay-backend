package com.sevennstack.autostay.identity.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
        @NotBlank @Size(max = 150) @Schema(example = "Ana López") String fullName,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9]{4,20}") @Schema(example = "analopez") String username,
        @NotBlank @Pattern(regexp = "Administrador|Gerente|Recepcionista|Camarera|Cocina")
        @Schema(allowableValues = {"Administrador", "Gerente", "Recepcionista", "Camarera", "Cocina"}, example = "Recepcionista") String role,
        @Positive @Schema(description = "Null or omitted clears the branch association", example = "1") Integer branchId,
        @Positive @Schema(description = "Null or omitted clears the staff shift; only for Recepcionista, Camarera and Cocina",
                example = "1") Integer staffShiftId,
        @Size(min = 8, max = 72)
        @Schema(description = "Optional replacement password; null or omitted keeps the current password. At most 72 UTF-8 bytes",
                format = "password", accessMode = Schema.AccessMode.WRITE_ONLY) String password) {
    @Override
    public String toString() {
        return "UpdateUserRequest[username=" + username + ", password=<redacted>]";
    }
}
