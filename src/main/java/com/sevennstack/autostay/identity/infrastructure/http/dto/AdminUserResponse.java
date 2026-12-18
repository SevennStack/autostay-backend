package com.sevennstack.autostay.identity.infrastructure.http.dto;

import com.sevennstack.autostay.identity.application.model.UserResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record AdminUserResponse(int id, String fullName, String username,
        @Schema(allowableValues = {"Administrador", "Gerente", "Recepcionista", "Camarera", "Cocina"}) String role,
        Integer branchId, Integer staffShiftId, boolean active, Instant createdAt) {
    public static AdminUserResponse from(UserResult user) {
        return new AdminUserResponse(user.id(), user.fullName(), user.username(), user.role().getName(),
                user.branchId(), user.staffShiftId(), user.active(), user.createdAt());
    }
}
