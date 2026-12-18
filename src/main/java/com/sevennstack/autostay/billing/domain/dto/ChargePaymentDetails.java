package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Represents a payment entry shown with a charge.
 *
 * @param paymentId payment identifier
 * @param method configured display name of the payment method
 * @param amount amount recorded by the payment
 * @param voided whether the payment was voided
 * @param paidAt server timestamp when the payment was recorded
 */
public record ChargePaymentDetails(int paymentId, String method, BigDecimal amount,
        boolean voided, Instant paidAt) {
}