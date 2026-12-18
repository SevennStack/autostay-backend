package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.ChargeDetails;
import com.sevennstack.autostay.billing.domain.dto.ChargePaymentDetails;
import com.sevennstack.autostay.billing.domain.enums.ChargeStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Exposes a charge summary and its payments in paginated history.
 *
 * @param chargeId charge identifier
 * @param receiptNumber simulated receipt identifier
 * @param chargedAt server timestamp when the charge was issued
 * @param roomNumber room assigned to the stay
 * @param roomType configured room type name
 * @param cashierName full name of the cashier who issued the charge
 * @param total final charge amount
 * @param balanceDue remaining amount after non-voided payments
 * @param status charge lifecycle status
 * @param payments payment history for the charge
 */
public record ChargeHistoryResponse(int chargeId, String receiptNumber, Instant chargedAt,
        String roomNumber, String roomType, String cashierName, BigDecimal total, BigDecimal balanceDue,
        ChargeStatus status, List<ChargePaymentResponse> payments) {
    /** Converts a charge projection to the history response.
     *
     * @param charge charge projection
     * @return history response
     */
    public static ChargeHistoryResponse from(ChargeDetails charge) {
        List<ChargePaymentResponse> payments = paymentResponses(charge.payments());
        return new ChargeHistoryResponse(charge.chargeId(), charge.receiptNumber(), charge.chargedAt(),
                charge.roomNumber(), charge.roomType(), charge.cashierName(), charge.total(),
                charge.balanceDue(), charge.status(), payments);
    }

    /** Maps payment details without stream callbacks. */
    private static List<ChargePaymentResponse> paymentResponses(List<ChargePaymentDetails> paymentDetails) {
        List<ChargePaymentResponse> payments = new ArrayList<>();
        for (ChargePaymentDetails payment : paymentDetails) {
            payments.add(ChargePaymentResponse.from(payment));
        }
        return payments;
    }
}