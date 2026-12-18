package com.sevennstack.autostay.stays.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.ChargeResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

/** Exposes the persisted charge breakdown returned by checkout.
 *
 * @param chargeId charge identifier
 * @param receiptNumber simulated charge receipt identifier
 * @param chargedAt charge creation timestamp
 * @param shiftPrice shift price after surcharge
 * @param overtimeMinutes elapsed overtime duration
 * @param overtimeIntervals billable overtime intervals
 * @param overtimeCharge total overtime amount
 * @param consumptionAmount delivered-order amount
 * @param visitCount eligible visits when created, null when reloaded from storage
 * @param discountPercentage discount percentage applied to lodging
 * @param discountAmount discount amount applied to lodging
 * @param appliedDeposit reservation deposit credited to the charge
 * @param total final charge amount
 */
public record ChargeSummaryResponse(
        @Schema(example = "105") int chargeId,
        @Schema(example = "CHG-0123456789ABCDEF") String receiptNumber,
        Instant chargedAt,
        BigDecimal shiftPrice,
        int overtimeMinutes,
        int overtimeIntervals,
        BigDecimal overtimeCharge,
        BigDecimal consumptionAmount,
        @Schema(nullable = true, description = "Null when the issued charge is reloaded; this count is not stored in the schema.")
        Long visitCount,
        BigDecimal discountPercentage,
        BigDecimal discountAmount,
        BigDecimal appliedDeposit,
        BigDecimal total) {
    /** Converts a persisted charge result into its checkout response. */
    public static ChargeSummaryResponse from(ChargeResult charge) {
        return new ChargeSummaryResponse(charge.chargeId(), charge.receiptNumber(), charge.chargedAt(),
                charge.shiftPrice(), charge.overtimeMinutes(), charge.overtimeIntervals(), charge.overtimeCharge(),
                charge.consumptionAmount(), charge.visitCount(), charge.discountPercentage(),
                charge.discountAmount(), charge.appliedDeposit(), charge.total());
    }
}