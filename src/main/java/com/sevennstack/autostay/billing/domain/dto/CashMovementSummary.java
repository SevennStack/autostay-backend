package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.util.List;

/** Holds cash payments and refunds used to calculate the register's expected drawer balance.
 *
 * @param cashPayments non-voided cash payments
 * @param cashRefunds recorded cash refunds
 * @param expectedCash opening float plus payments less cash refunds
 * @param paymentMethodBreakdown payments and refunds grouped by configured method
 */
public record CashMovementSummary(BigDecimal cashPayments, BigDecimal cashRefunds, BigDecimal expectedCash,
        List<CashPaymentMethodSummary> paymentMethodBreakdown) {
    /** Keeps the method breakdown immutable for callers. */
    public CashMovementSummary {
        paymentMethodBreakdown = List.copyOf(paymentMethodBreakdown);
    }
}