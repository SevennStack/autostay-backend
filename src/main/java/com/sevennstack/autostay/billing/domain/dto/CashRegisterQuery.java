package com.sevennstack.autostay.billing.domain.dto;

import com.sevennstack.autostay.billing.domain.enums.CashRegisterDirection;
import com.sevennstack.autostay.billing.domain.enums.CashRegisterSort;
import com.sevennstack.autostay.billing.domain.enums.CashRegisterStatus;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;

/** Carries branch-register filters and bounded database pagination.
 *
 * @param userId optional receptionist filter
 * @param status optional register status
 * @param page zero-based page index
 * @param size requested page size
 * @param sort allowlisted sort field
 * @param direction ordering direction
 */
public record CashRegisterQuery(Integer userId, CashRegisterStatus status, int page, int size,
        CashRegisterSort sort, CashRegisterDirection direction) {
    /** Validates query bounds and required sorting options. */
    public CashRegisterQuery {
        if ((userId != null && userId < 1) || page < 0 || size < 1 || size > 100
                || sort == null || direction == null) {
            throw new InvalidRequestException();
        }
    }

    /** Returns the row offset for this page. */
    public long offset() {
        return (long) page * size;
    }
}