package com.sevennstack.autostay.identity.infrastructure.http.dto;

import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import io.swagger.v3.oas.annotations.media.Schema;

public record UserResponse(
        @Schema(description = "User identifier", example = "1") int userId,
        @Schema(description = "Account username", example = "admin") String username,
        @Schema(description = "Current account role as named in the project requirements", example = "Administrador", allowableValues = {
                "Administrador", "Gerente", "Recepcionista", "Camarera", "Cocina"}) String role,
        @Schema(description = "Assigned branch identifier; may be null for an unassigned account.", example = "1") Integer branchId) {
    public static UserResponse from(AuthenticatedUser user) {
        return new UserResponse(user.userId(), user.username(), user.role().getName(), user.branchId());
    }
}
