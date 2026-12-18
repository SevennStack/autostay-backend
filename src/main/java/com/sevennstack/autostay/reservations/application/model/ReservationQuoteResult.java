package com.sevennstack.autostay.reservations.application.model;

import java.math.BigDecimal;
import java.time.Instant;

/** Holds the server-calculated reservation estimate without persisting a reservation or payment.
 *
 * @param estimatedAmount estimated stay price
 * @param depositPercentage configured deposit percentage
 * @param depositAmount estimated deposit amount
 * @param expiresAt expected arrival deadline after the configured no-show grace period
 */
public record ReservationQuoteResult(BigDecimal estimatedAmount, BigDecimal depositPercentage,
        BigDecimal depositAmount, Instant expiresAt) {
}