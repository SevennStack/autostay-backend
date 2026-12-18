package com.sevennstack.autostay.reservations.infrastructure.http.dto;

import com.sevennstack.autostay.reservations.domain.dto.ReservationQuery;
import com.sevennstack.autostay.reservations.domain.enums.ReservationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Defines reservation status filters and bounded pagination.
 *
 * @param status optional reservation status
 * @param page zero-based page index
 * @param size page size from 1 to 100
 */
public record ReservationListRequest(
        ReservationStatus status,
        @Min(0) @Schema(description = "Zero-based page index", defaultValue = "0") Integer page,
        @Min(1) @Max(100) @Schema(description = "Page size, from 1 to 100", defaultValue = "20") Integer size
) {
    /** Converts transport filters to a validated application query.
     *
     * @return reservation query
     */
    public ReservationQuery toQuery() {
        return new ReservationQuery(status, page == null ? 0 : page, size == null ? 20 : size);
    }
}