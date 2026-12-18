package com.sevennstack.autostay.housekeeping.infrastructure.http.dto;

import com.sevennstack.autostay.housekeeping.domain.dto.HousekeepingListQuery;
import com.sevennstack.autostay.housekeeping.domain.enums.HousekeepingDirection;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record HousekeepingSelectorRequest(@Size(max = 100) String q,
        @Min(0) @Schema(defaultValue = "0") Integer page,
        @Min(1) @Max(100) @Schema(defaultValue = "20") Integer size,
        @Schema(description = "Rooms: id/number/roomType. Housekeepers: id/fullName/openTasks") String sort,
        @Schema(defaultValue = "ASC") HousekeepingDirection direction) {
    public HousekeepingListQuery toQuery(String defaultSort) {
        return new HousekeepingListQuery(q, page == null ? 0 : page, size == null ? 20 : size,
                sort == null ? defaultSort : sort, direction == null ? HousekeepingDirection.ASC : direction);
    }
}
