package com.sevennstack.autostay.reservations.application.model;

import com.sevennstack.autostay.billing.domain.dto.PaymentResult;
import com.sevennstack.autostay.reservations.domain.dto.ReservationDetails;

/** Holds a created reservation and its recorded deposit payment.
 *
 * @param reservation persisted reservation
 * @param depositPayment payment result, or null when configuration requires no deposit
 */
public record ReservationCreationResult(ReservationDetails reservation, PaymentResult depositPayment) {
}