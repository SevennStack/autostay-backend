package com.sevennstack.autostay.reservations.domain.dto;

import java.math.BigDecimal;

/** Supplies the explicit refund choice for a manual reservation cancellation.
 *
 * @param refundDeposit whether to record a refund movement
 * @param refundAmount amount to return, or null to return all remaining refundable payments
 * @param paymentMethodCode configured method used to return the money
 * @param cashRegisterShiftId open register recording the refund
 */
public record ReservationCancellationCommand(boolean refundDeposit, BigDecimal refundAmount,
        String paymentMethodCode, Integer cashRegisterShiftId) {
}