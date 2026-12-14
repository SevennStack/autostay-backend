package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.domain.dto.RoomQuery;
import com.sevennstack.autostay.rooms.domain.enums.RoomSort;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import com.sevennstack.autostay.rooms.domain.enums.SortDirection;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

public record RoomListRequest(
        @Positive @Schema(description = "Defaults to the actor's branch; reception cannot select another branch", example = "1") Integer branchId,
        @Positive @Schema(description = "Exact catalog type ID", example = "1") Integer roomTypeId,
        @Schema(description = "Exact operational state") RoomStatus status,
        @Schema(description = "Administration: omit for all, true for active, false for inactive. Board: only true or omitted") Boolean active,
        @Schema(description = "Case-insensitive substring of room number OR garage number; 1–10 letters, digits or hyphens; blank is ignored", example = "101") String q,
        @Min(0) @Schema(description = "Zero-based page index", defaultValue = "0") Integer page,
        @Min(1) @Max(100) @Schema(description = "Page size, from 1 to 100", defaultValue = "20") Integer size,
        @Schema(allowableValues = {"id", "number", "garageNumber", "roomTypeId", "status", "statusSince"},
                defaultValue = "number", description = "One sort field. Ties are resolved by id in the same direction; text order is lexicographic") String sort,
        @Schema(defaultValue = "ASC") SortDirection direction) {
    public RoomQuery toQuery() {
        return new RoomQuery(branchId, roomTypeId, status, active, q,
                page == null ? 0 : page, size == null ? 20 : size,
                RoomSort.fromField(sort == null ? "number" : sort), direction == null ? SortDirection.ASC : direction);
    }
}
