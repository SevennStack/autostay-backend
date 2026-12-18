package com.sevennstack.autostay.identity.infrastructure.http.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record ChangePasswordRequest(
        @NotNull @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, description = "Current password; wrong values count toward the existing account lock policy") String currentPassword,
        @NotNull @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, description = "New password, at least 8 characters, nonblank and at most 72 UTF-8 bytes; never trimmed") String newPassword) {
}
