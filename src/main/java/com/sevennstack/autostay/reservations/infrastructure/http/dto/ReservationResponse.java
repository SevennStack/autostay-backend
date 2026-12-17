package com.sevennstack.autostay.reservations.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.PaymentResult;
import com.sevennstack.autostay.billing.infrastructure.http.dto.PaymentResponse;
import com.sevennstack.autostay.reservations.application.model.ReservationCreationResult;
import com.sevennstack.autostay.reservations.domain.dto.ReservationDetails;
import com.sevennstack.autostay.reservations.domain.enums.ReservationStatus;
import java.math.BigDecimal;
import java.time.Instant;

/** Defines the public reservation representation and its optional creation payment receipt.
 *
 * @param id reservation identifier
 * @param branchId owning branch
 * @param roomId reserved room identifier
 * @param roomNumber reserved room number
 * @param customerId resolved customer identifier
 * @param stayShiftId selected stay schedule
 * @param stayShiftCode selected stay schedule code
 * @param createdAt creation timestamp
 * @param expectedArrivalAt agreed arrival timestamp
 * @param estimatedAmount server-calculated estimate
 * @param depositPercentage configured deposit percentage
 * @param depositAmount required deposit amount
 * @param status current lifecycle status
 * @param depositRetained whether the deposit is retained
 * @param closedAt lifecycle completion timestamp
 * @param depositPayment payment and simulated receipt, present on creation
 */
public record ReservationResponse(int id, int branchId, int roomId, String roomNumber, int customerId,
        int stayShiftId, String stayShiftCode, Instant createdAt, Instant expectedArrivalAt,
        BigDecimal estimatedAmount, BigDecimal depositPercentage, BigDecimal depositAmount,
        ReservationStatus status, boolean depositRetained, Instant closedAt, PaymentResponse depositPayment) {
    /** Converts a reservation without a newly-created payment result.
     *
     * @param reservation persisted reservation
     * @return HTTP response
     */
    public static ReservationResponse from(ReservationDetails reservation) {
        return from(reservation, null);
    }

    /** Converts a reservation creation result into its HTTP representation.
     *
     * @param result created reservation and payment result
     * @return HTTP response
     */
    public static ReservationResponse from(ReservationCreationResult result) {
        PaymentResponse payment = null;
        PaymentResult paymentResult = result.depositPayment();
        if (paymentResult != null) {
            payment = PaymentResponse.from(paymentResult);
        }
        return from(result.reservation(), payment);
    }

    /** Builds a response while keeping the payment receipt optional for list and detail queries. */
    private static ReservationResponse from(ReservationDetails reservation, PaymentResponse payment) {
        return new ReservationResponse(reservation.id(), reservation.branchId(), reservation.roomId(),
                reservation.roomNumber(), reservation.customerId(), reservation.stayShiftId(),
                reservation.stayShiftCode(), reservation.createdAt(), reservation.expectedArrivalAt(),
                reservation.estimatedAmount(), reservation.depositPercentage(), reservation.depositAmount(),
                reservation.status(), reservation.depositRetained(), reservation.closedAt(), payment);
    }
}