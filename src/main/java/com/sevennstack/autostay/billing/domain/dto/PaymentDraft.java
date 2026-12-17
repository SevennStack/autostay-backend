package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Contains validated values to persist one payment against exactly one financial target.
 *
 * @param chargeId charge target, or null for a reservation payment
 * @param reservationId reservation target, or null for a charge payment
 * @param cashRegisterShiftId receiving cash register
 * @param paymentMethodId configured payment method
 * @param amount normalized amount collected
 * @param reference optional simulated authorization reference
 * @param userId authenticated cashier
 * @param paidAt server-generated payment time
 */
public record PaymentDraft(Integer chargeId, Integer reservationId, int cashRegisterShiftId,
        short paymentMethodId, BigDecimal amount, String reference, int userId, Instant paidAt) {
}