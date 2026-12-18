package com.sevennstack.autostay.reservations.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.PaymentResult;
import com.sevennstack.autostay.billing.infrastructure.http.dto.PaymentResponse;
import com.sevennstack.autostay.reservations.application.model.ReservationCreationResult;
import com.sevennstack.autostay.reservations.domain.dto.ReservationDetails;
import com.sevennstack.autostay.reservations.domain.enums.ReservationStatus;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.math.BigDecimal;
import java.time.Instant;

/** Defines the public reservation representation and its optional creation payment receipt.
 *
 * @param id reservation identifier
 * @param branchId owning branch
 * @param roomId reserved room identifier
 * @param roomNumber reserved room number
 * @param roomType room type display name
 * @param customerId resolved customer identifier
 * @param plate customer's vehicle plate, masked for roles outside reception and management
 * @param anonymousCode customer's anonymous identifier, when present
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
 * @param expiresAt expected arrival deadline after the configured no-show grace period
 * @param depositPayment payment and simulated receipt, present on creation
 */
public record ReservationResponse(int id, int branchId, int roomId, String roomNumber, String roomType,
        int customerId, String plate, String anonymousCode, int stayShiftId, String stayShiftCode,
        Instant createdAt, Instant expectedArrivalAt,
        BigDecimal estimatedAmount, BigDecimal depositPercentage, BigDecimal depositAmount,
        ReservationStatus status, boolean depositRetained, Instant closedAt, Instant expiresAt,
        PaymentResponse depositPayment) {
    /** Converts a reservation without a newly-created payment result.
     *
     * @param reservation persisted reservation
     * @param actor authenticated response recipient
     * @return HTTP response
     */
    public static ReservationResponse from(ReservationDetails reservation, AuthenticatedUser actor) {
        return from(reservation, null, actor);
    }

    /** Converts a reservation creation result into its HTTP representation.
     *
     * @param result created reservation and payment result
     * @param actor authenticated response recipient
     * @return HTTP response
     */
    public static ReservationResponse from(ReservationCreationResult result, AuthenticatedUser actor) {
        PaymentResponse payment = null;
        PaymentResult paymentResult = result.depositPayment();
        if (paymentResult != null) {
            payment = PaymentResponse.from(paymentResult);
        }
        return from(result.reservation(), payment, actor);
    }

    /** Builds a response while keeping the payment receipt optional for list and detail queries.
     *
     * @param reservation reservation data
     * @param payment optional newly-created payment receipt
     * @param actor authenticated response recipient
     * @return reservation response with role-appropriate plate visibility
     */
    private static ReservationResponse from(ReservationDetails reservation, PaymentResponse payment,
            AuthenticatedUser actor) {
        return new ReservationResponse(reservation.id(), reservation.branchId(), reservation.roomId(),
                reservation.roomNumber(), reservation.roomType(), reservation.customerId(),
                visiblePlate(reservation.licensePlate(), actor), reservation.anonymousCode(),
                reservation.stayShiftId(), reservation.stayShiftCode(), reservation.createdAt(),
                reservation.expectedArrivalAt(),
                reservation.estimatedAmount(), reservation.depositPercentage(), reservation.depositAmount(),
                reservation.status(), reservation.depositRetained(), reservation.closedAt(),
                reservation.expiresAt(), payment);
    }

    /** Masks the plate unless the actor is in reception or management.
     *
     * @param plate stored vehicle plate
     * @param actor authenticated response recipient
     * @return visible plate value
     */
    private static String visiblePlate(String plate, AuthenticatedUser actor) {
        if (plate == null) {
            return null;
        }
        if (actor != null && (actor.role() == Role.RECEPTIONIST || actor.role() == Role.MANAGER)) {
            return plate;
        }
        if (plate.length() <= 4) {
            return "*".repeat(plate.length());
        }
        int hiddenCharacters = plate.length() - 4;
        return plate.substring(0, 1) + "*".repeat(hiddenCharacters) + plate.substring(plate.length() - 3);
    }
}