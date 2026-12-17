package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;

/** Holds the locked reservation state and deposit limit used to validate a reservation payment.
 *
 * @param reservationId reservation identifier
 * @param branchId branch owning the reservation's room
 * @param status current reservation status
 * @param depositAmount maximum amount payable toward the reservation deposit
 */
public record ReservationPaymentTarget(int reservationId, int branchId, String status,
        BigDecimal depositAmount) {
}