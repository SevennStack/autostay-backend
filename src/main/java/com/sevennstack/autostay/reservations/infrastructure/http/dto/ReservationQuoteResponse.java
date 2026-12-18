package com.sevennstack.autostay.reservations.infrastructure.http.dto;

import com.sevennstack.autostay.reservations.application.model.ReservationQuoteResult;
import java.math.BigDecimal;
import java.time.Instant;

/** Defines the public response for a read-only reservation quote.
 *
 * @param estimatedAmount estimated stay price
 * @param depositPercentage configured deposit percentage
 * @param depositAmount estimated deposit amount
 * @param expiresAt expected arrival deadline after the configured no-show grace period
 */
public record ReservationQuoteResponse(BigDecimal estimatedAmount, BigDecimal depositPercentage,
        BigDecimal depositAmount, Instant expiresAt) {
    /** Converts an application quote to its HTTP representation.
     *
     * @param quote calculated reservation estimate
     * @return public response payload
     */
    public static ReservationQuoteResponse from(ReservationQuoteResult quote) {
        return new ReservationQuoteResponse(quote.estimatedAmount(), quote.depositPercentage(),
                quote.depositAmount(), quote.expiresAt());
    }
}