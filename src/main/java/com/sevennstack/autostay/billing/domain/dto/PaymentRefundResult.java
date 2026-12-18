package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.util.List;

/** Holds refund movements and the remaining refundable amount for a reservation deposit.
 *
 * @param refundedAmount total amount returned by this operation
 * @param refundableBalanceRemaining amount still eligible for return
 * @param refunds persisted movements linked to their original payments
 */
public record PaymentRefundResult(BigDecimal refundedAmount, BigDecimal refundableBalanceRemaining,
        List<RefundDetails> refunds) {
    /** Prevents callers from changing the recorded refund list. */
    public PaymentRefundResult {
        refunds = List.copyOf(refunds);
    }
}