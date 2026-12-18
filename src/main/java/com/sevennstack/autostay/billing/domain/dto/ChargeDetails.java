package com.sevennstack.autostay.billing.domain.dto;

import com.sevennstack.autostay.billing.domain.enums.ChargeStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Provides charge history, receipt breakdown, and associated payment details.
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
public record ChargeDetails(int chargeId, String receiptNumber, int stayId, int cashRegisterShiftId,
        Instant chargedAt, String roomNumber, String roomType, String cashierName,
        BigDecimal shiftPrice, int overtimeMinutes, int overtimeIntervals, BigDecimal overtimeCharge,
        BigDecimal consumptionAmount, BigDecimal discountPercentage, BigDecimal discountAmount,
        BigDecimal appliedDeposit, BigDecimal total, BigDecimal balanceDue, ChargeStatus status,
        List<ChargePaymentDetails> payments) {
    /** Keeps payment history immutable for callers. */
    public ChargeDetails {
        payments = List.copyOf(payments);
    }
}