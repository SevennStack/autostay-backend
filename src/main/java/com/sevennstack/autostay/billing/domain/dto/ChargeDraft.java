package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Holds the validated charge breakdown to persist.
 *
 * @param receiptNumber generated receipt identifier
 * @param stayId charged stay identifier
 * @param cashRegisterShiftId register shift receiving the charge
 * @param userId authenticated cashier identifier
 * @param chargedAt server time when the charge is created
 * @param shiftPrice shift price after the historical surcharge
 * @param overtimeMinutes elapsed overtime minutes
 * @param overtimeIntervals billable overtime intervals
 * @param overtimeCharge total overtime amount
 * @param consumptionAmount backend-calculated consumption amount
 * @param discountPercentage applied monthly visit discount percentage
 * @param discountAmount discount amount applied to lodging only
 * @param appliedDeposit reservation deposit applied to the charge
 * @param total final amount after discount and deposit
 */
public record ChargeDraft(
        String receiptNumber,
        int stayId,
        int cashRegisterShiftId,
        int userId,
        Instant chargedAt,
        BigDecimal shiftPrice,
        int overtimeMinutes,
        int overtimeIntervals,
        BigDecimal overtimeCharge,
        BigDecimal consumptionAmount,
        BigDecimal discountPercentage,
        BigDecimal discountAmount,
        BigDecimal appliedDeposit,
        BigDecimal total
) {
}