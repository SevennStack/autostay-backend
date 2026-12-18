package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.ChargeDetails;
import com.sevennstack.autostay.billing.domain.dto.ChargePaymentDetails;
import com.sevennstack.autostay.billing.domain.enums.ChargeStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Exposes a complete simulated receipt and payment history.
 *
 * @param chargeId charge identifier
 * @param receiptNumber simulated receipt identifier
 * @param stayId charged stay identifier
 * @param cashRegisterShiftId receiving cash-register shift
 * @param chargedAt server timestamp when the charge was issued
 * @param roomNumber room assigned to the stay
 * @param roomType configured room type name
 * @param cashierName full name of the cashier who issued the charge
 * @param shiftPrice shift price after the historical surcharge
 * @param overtimeMinutes elapsed overtime duration
 * @param overtimeIntervals billable overtime intervals
 * @param overtimeCharge total overtime amount
 * @param consumptionAmount total consumption amount
 * @param discountPercentage discount percentage applied to lodging
 * @param discountAmount discount amount applied to lodging
 * @param appliedDeposit reservation deposit credited to the charge
 * @param total final charge amount
 * @param balanceDue remaining amount after non-voided payments
 * @param status charge lifecycle status
 * @param payments payment history for the charge
 */
public record ChargeResponse(int chargeId, String receiptNumber, int stayId, int cashRegisterShiftId,
        Instant chargedAt, String roomNumber, String roomType, String cashierName,
        BigDecimal shiftPrice, int overtimeMinutes, int overtimeIntervals, BigDecimal overtimeCharge,
        BigDecimal consumptionAmount, BigDecimal discountPercentage, BigDecimal discountAmount,
        BigDecimal appliedDeposit, BigDecimal total, BigDecimal balanceDue, ChargeStatus status,
        List<ChargePaymentResponse> payments) {
    /** Converts a charge projection to its complete receipt response.
     *
     * @param charge charge projection
     * @return complete receipt response
     */
    public static ChargeResponse from(ChargeDetails charge) {
        List<ChargePaymentResponse> payments = new ArrayList<>();
        for (ChargePaymentDetails payment : charge.payments()) {
            payments.add(ChargePaymentResponse.from(payment));
        }
        return new ChargeResponse(charge.chargeId(), charge.receiptNumber(), charge.stayId(),
                charge.cashRegisterShiftId(), charge.chargedAt(), charge.roomNumber(), charge.roomType(),
                charge.cashierName(), charge.shiftPrice(), charge.overtimeMinutes(), charge.overtimeIntervals(),
                charge.overtimeCharge(), charge.consumptionAmount(), charge.discountPercentage(),
                charge.discountAmount(), charge.appliedDeposit(), charge.total(), charge.balanceDue(),
                charge.status(), payments);
    }
}