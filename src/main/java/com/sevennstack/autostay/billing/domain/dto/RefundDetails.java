package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Holds one immutable refund movement linked to its original payment.
 *
 * @param id refund identifier
 * @param paymentId original payment identifier
 * @param reference simulated refund reference
 * @param cashRegisterShiftId register recording the outflow
 * @param paymentMethodCode configured refund method
 * @param amount amount returned
 * @param userId receptionist who recorded the refund
 * @param refundedAt server timestamp
 */
public record RefundDetails(int id, int paymentId, String reference, int cashRegisterShiftId,
        String paymentMethodCode, BigDecimal amount, int userId, Instant refundedAt) {
}