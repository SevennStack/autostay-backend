package com.sevennstack.autostay.billing.domain.dto;

import com.sevennstack.autostay.billing.domain.enums.ChargeStatus;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import java.time.Instant;

/** Carries charge-history filters and bounded database pagination.
 *
 * @param status optional charge status
 * @param from inclusive earliest charge timestamp
 * @param to inclusive latest charge timestamp
 * @param page zero-based page index
 * @param size requested page size
 */
public record ChargeQuery(ChargeStatus status, Instant from, Instant to, int page, int size) {
    /** Validates charge filters and pagination bounds. */
    public ChargeQuery {
        if (page < 0 || size < 1 || size > 100
                || (from != null && to != null && from.isAfter(to))) {
            throw new InvalidRequestException();
        }
    }

    /** Returns the row offset for this page. */
    public long offset() {
        return (long) page * size;
    }
}