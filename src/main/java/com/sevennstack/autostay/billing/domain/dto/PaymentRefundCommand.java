package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;

/** Requests a full or partial return of a reservation deposit.
 *
 * @param amount requested refund amount, or null to return all remaining refundable payments
 * @param paymentMethodCode configured method used to return the money
 * @param cashRegisterShiftId open register recording the refund
 */
public record PaymentRefundCommand(BigDecimal amount, String paymentMethodCode, int cashRegisterShiftId) {
}