package com.sevennstack.autostay.reservations.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.RefundDetails;
import com.sevennstack.autostay.reservations.application.model.ReservationCancellationResult;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Defines the result of cancellation and any separately recorded refund movements.
 *
 * @param reservation cancelled reservation
 * @param refundedAmount total amount returned by this cancellation
 * @param refunds audit-linked movements against original payments
 */
public record ReservationCancellationResponse(ReservationResponse reservation, BigDecimal refundedAmount,
        List<RefundMovementResponse> refunds) {
    /** Converts a cancellation result into its HTTP representation.
     *
     * @param result cancelled reservation and optional refund result
     * @param actor authenticated response recipient
     * @return response payload
     */
    public static ReservationCancellationResponse from(ReservationCancellationResult result,
            AuthenticatedUser actor) {
        List<RefundMovementResponse> refunds = new ArrayList<>();
        BigDecimal refundedAmount = BigDecimal.ZERO.setScale(2);
        if (result.refund() != null) {
            refundedAmount = result.refund().refundedAmount();
            for (RefundDetails refund : result.refund().refunds()) {
                refunds.add(RefundMovementResponse.from(refund));
            }
        }
        return new ReservationCancellationResponse(ReservationResponse.from(result.reservation(), actor),
                refundedAmount, List.copyOf(refunds));
    }

    /** Defines one recorded refund movement. */
    public record RefundMovementResponse(int id, int paymentId, String reference, int cashRegisterShiftId,
            String paymentMethodCode, BigDecimal amount, int userId, Instant refundedAt) {
        /** Converts a persisted refund movement to its public representation. */
        private static RefundMovementResponse from(RefundDetails refund) {
            return new RefundMovementResponse(refund.id(), refund.paymentId(), refund.reference(),
                    refund.cashRegisterShiftId(), refund.paymentMethodCode(), refund.amount(),
                    refund.userId(), refund.refundedAt());
        }
    }
}