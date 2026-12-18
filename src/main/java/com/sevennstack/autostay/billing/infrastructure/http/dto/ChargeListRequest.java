package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.ChargeQuery;
import com.sevennstack.autostay.billing.domain.enums.ChargeStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.OffsetDateTime;
import org.springframework.format.annotation.DateTimeFormat;

/** Defines charge-history filters and pagination for the HTTP API.
 *
 * @param status optional issued or voided state
 * @param from inclusive ISO-8601 start timestamp
 * @param to inclusive ISO-8601 end timestamp
 * @param page zero-based page index
 * @param size page size from 1 to 100
 */
public record ChargeListRequest(
        ChargeStatus status,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        @Schema(description = "Inclusive ISO-8601 timestamp with timezone") OffsetDateTime from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        @Schema(description = "Inclusive ISO-8601 timestamp with timezone") OffsetDateTime to,
        @Min(0) @Schema(description = "Zero-based page index", defaultValue = "0") Integer page,
        @Min(1) @Max(100) @Schema(description = "Page size, from 1 to 100", defaultValue = "15") Integer size
) {
    /** Converts transport filters to the validated domain query.
     *
     * @return charge-history query
     */
    public ChargeQuery toQuery() {
        return new ChargeQuery(status, from == null ? null : from.toInstant(),
                to == null ? null : to.toInstant(), page == null ? 0 : page, size == null ? 15 : size);
    }
}