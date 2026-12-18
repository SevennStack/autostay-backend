package com.sevennstack.autostay.stays.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.ChargeResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

/** Exposes the billing breakdown returned by the authoritative billing calculation. */
public record ChargeSummaryResponse(
        @Schema(example = "105") int chargeId,
        @Schema(example = "CHG-0123456789ABCDEF") String receiptNumber,
        Instant chargedAt,
        BigDecimal shiftPrice,
        int overtimeMinutes,
        int overtimeIntervals,
        BigDecimal overtimeCharge,
        BigDecimal consumptionAmount,
        long visitCount,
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