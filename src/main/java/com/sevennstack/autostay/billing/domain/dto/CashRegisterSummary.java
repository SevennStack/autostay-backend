package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Holds the server-calculated cash totals shown before a register is closed.
 *
 * @param cashRegisterId register identifier
 * @param openedAt opening timestamp
 * @param openingAmount initial cash float
 * @param cashPayments non-voided cash payments recorded in the register
 * @param cashRefunds cash refunds recorded in the register
 * @param expectedCash opening float plus payments less cash refunds
 */
public record CashRegisterSummary(int cashRegisterId, Instant openedAt, BigDecimal openingAmount,
        BigDecimal cashPayments, BigDecimal cashRefunds, BigDecimal expectedCash) {
}