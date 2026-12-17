package com.sevennstack.autostay.reservations.application.model;

import com.sevennstack.autostay.billing.domain.dto.PaymentRefundResult;
import com.sevennstack.autostay.reservations.domain.dto.ReservationDetails;

/** Holds the cancelled reservation and any recorded refund movements.
 *
 * @param reservation cancelled reservation
 * @param refund refund result, or null when the deposit was retained
 */
public record ReservationCancellationResult(ReservationDetails reservation, PaymentRefundResult refund) {
}