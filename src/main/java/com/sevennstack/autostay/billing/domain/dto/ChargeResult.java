package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Returns the stored charge identifier and its complete calculated breakdown.
 *
 * @param chargeId persisted charge identifier
 * @param receiptNumber generated receipt identifier
 * @param stayId charged stay identifier
 * @param chargedAt server time when the charge was created
 * @param shiftPrice shift price after the historical surcharge
 * @param overtimeMinutes elapsed overtime minutes
 * @param overtimeIntervals billable overtime intervals
 * @param overtimeCharge total overtime amount
 * @param consumptionAmount backend-calculated consumption amount
 * @param visitCount eligible monthly visits including the current stay, or null when loaded from storage
 * @param discountPercentage applied monthly visit discount percentage
 * @param discountAmount discount amount applied to lodging only
 * @param appliedDeposit reservation deposit applied to the charge
 * @param total final amount after discount and deposit
 */
public record ChargeResult(
        int chargeId,
        String receiptNumber,
        int stayId,
        Instant chargedAt,
        BigDecimal shiftPrice,
        int overtimeMinutes,
        int overtimeIntervals,
        BigDecimal overtimeCharge,
        BigDecimal consumptionAmount,
        Long visitCount,
        BigDecimal discountPercentage,
        BigDecimal discountAmount,
        BigDecimal appliedDeposit,
        BigDecimal total
) {
}