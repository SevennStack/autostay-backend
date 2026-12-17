package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.PaymentDetails;
import com.sevennstack.autostay.billing.domain.dto.PaymentResult;
import java.math.BigDecimal;
import java.time.Instant;

/** Defines the HTTP response with the payment, simulated receipt, and updated balance.
 *
 * @param payment persisted payment details
 * @param receipt simulated receipt details
 * @param balanceDue remaining amount payable on the target
 */
public record PaymentResponse(PaymentEntry payment, SimulatedReceipt receipt, BigDecimal balanceDue) {
    /** Converts a use-case result into the public HTTP representation.
     *
     * @param result payment result
     * @return response payload
     */
    public static PaymentResponse from(PaymentResult result) {
        PaymentDetails details = result.payment();
        PaymentEntry payment = new PaymentEntry(details.paymentId(), details.chargeId(),
                details.reservationId(), details.cashRegisterShiftId(), details.paymentMethodCode(),
                details.amount(), details.userId(), details.paidAt(), details.voided());
        SimulatedReceipt receipt = new SimulatedReceipt(result.receiptNumber(),
                result.chargeReceiptNumber(), details.paymentId(), details.amount(),
                details.paymentMethodCode(), details.paidAt());
        return new PaymentResponse(payment, receipt, result.balanceDue());
    }

    /** Defines the persisted payment fields returned by the API.
     *
     * @param paymentId payment identifier
     * @param chargeId charge target, or null for a reservation payment
     * @param reservationId reservation target, or null for a charge payment
     * @param cashRegisterShiftId receiving cash register
     * @param paymentMethodCode configured method code
     * @param amount amount collected
     * @param userId cashier who recorded the payment
     * @param paidAt server payment time
     * @param voided whether the payment has been voided
     */
    public record PaymentEntry(int paymentId, Integer chargeId, Integer reservationId,
            int cashRegisterShiftId, String paymentMethodCode, BigDecimal amount, int userId,
            Instant paidAt, boolean voided) {
    }

    /** Defines the simulated receipt returned for a newly recorded or voided payment.
     *
     * @param paymentReceiptNumber simulated payment receipt identifier
     * @param chargeReceiptNumber associated charge receipt, or null for a reservation payment
     * @param paymentId payment identifier
     * @param amount amount collected
     * @param paymentMethodCode configured method code
     * @param issuedAt original server payment time
     */
    public record SimulatedReceipt(String paymentReceiptNumber, String chargeReceiptNumber,
            int paymentId, BigDecimal amount, String paymentMethodCode, Instant issuedAt) {
    }
}