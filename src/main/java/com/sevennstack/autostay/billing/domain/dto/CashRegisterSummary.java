package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Holds the server-calculated cash totals shown before a register is closed.
 *
 * @param cashRegisterId register identifier
 * @param openedAt opening timestamp
 * @param openingAmount initial cash float
 * @param cashPayments non-voided cash payments recorded in the register
 * @param expectedCash opening float plus cash payments
 */
public record CashRegisterSummary(int cashRegisterId, Instant openedAt, BigDecimal openingAmount,
        BigDecimal cashPayments, BigDecimal expectedCash) {
}