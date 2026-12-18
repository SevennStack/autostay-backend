package com.sevennstack.autostay.identity.infrastructure.http.dto;

import com.sevennstack.autostay.identity.domain.dto.UserQuery;
import com.sevennstack.autostay.identity.domain.enums.UserSort;
import com.sevennstack.autostay.shared.domain.enums.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record UserListRequest(
        @Size(max = 150) @Schema(description = "Literal case-insensitive substring of fullName OR username; blank is ignored") String q,
        @Pattern(regexp = "[A-Za-z0-9]{4,20}") @Schema(description = "Exact, case-sensitive username") String username,
        @Pattern(regexp = "Administrador|Gerente|Recepcionista|Camarera|Cocina")
        @Schema(allowableValues = {"Administrador", "Gerente", "Recepcionista", "Camarera", "Cocina"}) String role,
        @Positive @Schema(description = "Exact branch ID") Integer branchId,
        @Positive @Schema(description = "Exact staff shift ID") Integer staffShiftId,
        @Schema(description = "Omit to include active and inactive users") Boolean active,
        @Min(0) @Schema(defaultValue = "0") Integer page,
        @Min(1) @Max(100) @Schema(defaultValue = "20") Integer size,
        @Schema(defaultValue = "username", allowableValues = {"id", "fullName", "username", "role", "branchId", "staffShiftId", "active", "createdAt"}) String sort,
        @Pattern(regexp = "ASC|DESC") @Schema(defaultValue = "ASC", allowableValues = {"ASC", "DESC"}) String direction) {
    public UserQuery toQuery() {
        return new UserQuery(q, username, role == null ? null : Role.fromName(role), branchId, staffShiftId, active,
                page == null ? 0 : page, size == null ? 20 : size,
                UserSort.fromField(sort == null ? "username" : sort), direction == null || direction.equals("ASC"));
    }
}
