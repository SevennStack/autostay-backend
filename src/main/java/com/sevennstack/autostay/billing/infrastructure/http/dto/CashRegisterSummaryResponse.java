package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.CashRegisterSummary;
import java.math.BigDecimal;
import java.time.Instant;

/** Defines the HTTP representation of a pre-close cash summary.
 *
 * @param cashRegisterId register identifier
 * @param openedAt opening timestamp
 * @param openingAmount initial cash float
 * @param cashPayments non-voided cash payments
 * @param cashRefunds cash refunds returned from the drawer
 * @param expectedCash server-calculated total expected in the drawer
 */
public record CashRegisterSummaryResponse(int cashRegisterId, Instant openedAt, BigDecimal openingAmount,
        BigDecimal cashPayments, BigDecimal cashRefunds, BigDecimal expectedCash) {
    /** Converts a calculated summary into its HTTP representation.
     *
     * @param summary calculated cash summary
     * @return response payload
     */
    public static CashRegisterSummaryResponse from(CashRegisterSummary summary) {
        return new CashRegisterSummaryResponse(summary.cashRegisterId(), summary.openedAt(),
                summary.openingAmount(), summary.cashPayments(), summary.cashRefunds(), summary.expectedCash());
    }
}