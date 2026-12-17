package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;

/** Holds cash payments and refunds used to calculate the register's expected drawer balance.
 *
 * @param cashPayments non-voided cash payments
 * @param cashRefunds recorded cash refunds
 * @param expectedCash opening float plus payments less cash refunds
 */
public record CashMovementSummary(BigDecimal cashPayments, BigDecimal cashRefunds, BigDecimal expectedCash) {
}