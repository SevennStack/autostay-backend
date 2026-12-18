package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Contains the validated fields required to record a simulated payment refund.
 *
 * @param paymentId original payment being refunded
 * @param reference simulated refund reference
 * @param cashRegisterShiftId register recording the outflow
 * @param paymentMethodId configured method used to return the money
 * @param amount amount returned
 * @param userId receptionist recording the refund
 * @param refundedAt server timestamp
 */
public record RefundDraft(int paymentId, String reference, int cashRegisterShiftId, short paymentMethodId,
        BigDecimal amount, int userId, Instant refundedAt) {
}