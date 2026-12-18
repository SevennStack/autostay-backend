package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.ChargePaymentDetails;
import java.math.BigDecimal;
import java.time.Instant;

/** Exposes one payment entry in charge history or a simulated receipt.
 *
 * @param paymentId payment identifier
 * @param method configured display name of the payment method
 * @param amount recorded payment amount
 * @param voided whether the payment has been voided
 * @param paidAt server timestamp when the payment was recorded
 */
public record ChargePaymentResponse(int paymentId, String method, BigDecimal amount,
        boolean voided, Instant paidAt) {
    /** Converts a domain payment projection to the HTTP representation.
     *
     * @param payment charge payment details
     * @return public payment response
     */
    public static ChargePaymentResponse from(ChargePaymentDetails payment) {
        return new ChargePaymentResponse(payment.paymentId(), payment.method(), payment.amount(),
                payment.voided(), payment.paidAt());
    }
}