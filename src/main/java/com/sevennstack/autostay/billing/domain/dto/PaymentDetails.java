package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Holds a persisted payment and its current audit-relevant state.
 *
 * @param paymentId payment identifier
 * @param chargeId charge target, or null for a reservation payment
 * @param reservationId reservation target, or null for a charge payment
 * @param cashRegisterShiftId receiving cash register
 * @param paymentMethodId configured payment method identifier
 * @param paymentMethodCode stable payment method code
 * @param amount amount collected
 * @param reference optional simulated authorization reference
 * @param userId cashier who recorded the payment
 * @param paidAt server payment time
 * @param voided whether the payment has been voided
 */
public record PaymentDetails(int paymentId, Integer chargeId, Integer reservationId,
        int cashRegisterShiftId, short paymentMethodId, String paymentMethodCode, BigDecimal amount,
        String reference, int userId, Instant paidAt, boolean voided) {
}