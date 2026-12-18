package com.sevennstack.autostay.housekeeping.infrastructure.http.dto;

import com.sevennstack.autostay.housekeeping.domain.dto.CleaningTaskQuery;
import com.sevennstack.autostay.housekeeping.domain.dto.HousekeepingListQuery;
import com.sevennstack.autostay.housekeeping.domain.enums.CleaningTaskStatus;
import com.sevennstack.autostay.housekeeping.domain.enums.HousekeepingDirection;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

public record CleaningTaskListRequest(
        @Schema(description = "Comma-separated statuses; defaults to open tasks plus tasks completed today") String status,
        @Positive Integer housekeeperId, @Size(max = 100) String q,
        @Min(0) @Schema(defaultValue = "0") Integer page,
        @Min(1) @Max(100) @Schema(defaultValue = "20") Integer size,
        @Schema(defaultValue = "createdAt", allowableValues = {"id", "createdAt", "roomNumber", "status"}) String sort,
        @Schema(defaultValue = "DESC") HousekeepingDirection direction) {
    public CleaningTaskQuery toQuery() {
        Set<CleaningTaskStatus> statuses = null;
        if (status != null) {
            try {
                statuses = Arrays.stream(status.split(",", -1)).map(String::strip)
                        .map(CleaningTaskStatus::valueOf).collect(Collectors.toSet());
            } catch (IllegalArgumentException exception) {
                throw new InvalidRequestException();
            }
        }
        return new CleaningTaskQuery(statuses, housekeeperId, new HousekeepingListQuery(q, page == null ? 0 : page,
                size == null ? 20 : size, sort == null ? "createdAt" : sort, direction == null ? HousekeepingDirection.DESC : direction));
    }
}
