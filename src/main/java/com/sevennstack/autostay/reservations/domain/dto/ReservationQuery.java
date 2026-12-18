package com.sevennstack.autostay.reservations.domain.dto;

import com.sevennstack.autostay.reservations.domain.enums.ReservationStatus;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;

/** Carries reservation filters and bounded database pagination.
 *
 * @param status optional lifecycle filter
 * @param page zero-based page index
 * @param size requested page size
 */
public record ReservationQuery(ReservationStatus status, int page, int size) {
    /** Validates reservation-list pagination. */
    public ReservationQuery {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidRequestException();
        }
    }

    /** Returns the row offset for this page. */
    public long offset() {
        return (long) page * size;
    }
}