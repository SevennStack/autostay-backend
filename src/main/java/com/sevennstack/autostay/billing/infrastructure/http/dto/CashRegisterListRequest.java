package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.CashRegisterQuery;
import com.sevennstack.autostay.billing.domain.enums.CashRegisterDirection;
import com.sevennstack.autostay.billing.domain.enums.CashRegisterSort;
import com.sevennstack.autostay.billing.domain.enums.CashRegisterStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

/** Defines the HTTP filters and pagination for cash-register history.
 *
 * @param userId optional receptionist identifier filter
 * @param status optional OPEN or CLOSED status filter
 * @param page zero-based page index
 * @param size page size from 1 to 100
 * @param sort allowlisted ordering field
 * @param direction ordering direction
 */
public record CashRegisterListRequest(
        @Positive Integer userId,
        CashRegisterStatus status,
        @Min(0) @Schema(description = "Zero-based page index", defaultValue = "0") Integer page,
        @Min(1) @Max(100) @Schema(description = "Page size, from 1 to 100", defaultValue = "20") Integer size,
        @Schema(allowableValues = {"id", "openedAt", "status"}, defaultValue = "openedAt") String sort,
        @Schema(defaultValue = "DESC") CashRegisterDirection direction
) {
    /** Converts the transport filters to a validated application query.
     *
     * @return cash-register query
     */
    public CashRegisterQuery toQuery() {
        return new CashRegisterQuery(userId, status, page == null ? 0 : page, size == null ? 20 : size,
                CashRegisterSort.fromField(sort == null ? "openedAt" : sort),
                direction == null ? CashRegisterDirection.DESC : direction);
    }
}