package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.domain.dto.BranchQuery;
import com.sevennstack.autostay.rooms.domain.enums.BranchSort;
import com.sevennstack.autostay.rooms.domain.enums.SortDirection;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record BranchListRequest(
        @Size(max = 100) @Schema(description = "Case-insensitive literal substring of branch name; blank is ignored", example = "Central") String q,
        @Min(0) @Schema(defaultValue = "0", description = "Zero-based page index") Integer page,
        @Min(1) @Max(100) @Schema(defaultValue = "20", description = "Page size, from 1 to 100") Integer size,
        @Schema(defaultValue = "name", allowableValues = {"id", "name"}) String sort,
        @Schema(defaultValue = "ASC") SortDirection direction) {
    public BranchQuery toQuery() {
        return new BranchQuery(null, q, page == null ? 0 : page, size == null ? 20 : size,
                BranchSort.fromField(sort == null ? "name" : sort), direction == null ? SortDirection.ASC : direction);
    }
}
