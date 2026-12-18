package com.sevennstack.autostay.stays.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.ChargePreview;
import com.sevennstack.autostay.orders.domain.dto.CheckoutConsumptionLine;
import com.sevennstack.autostay.stays.application.model.StayCheckoutPreview;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Exposes the current authoritative checkout calculation without creating financial records.
 *
 * @param stayId active stay identifier
 * @param roomNumber room assigned to the stay
 * @param roomType historical room type name
 * @param stayShiftCode configured stay-shift code
 * @param stayShiftName configured stay-shift name
 * @param plate customer's vehicle plate, when available
 * @param anonymousCode customer's anonymous identifier, when available
 * @param checkInAt recorded check-in timestamp
 * @param scheduledEndAt recorded end of the purchased shift
 * @param calculatedAt server-generated preview timestamp
 * @param stayedMinutes elapsed time since check-in
 * @param graceMinutes configured overtime grace period
 * @param overtimeMinutes elapsed overtime duration
 * @param overtimeIntervals billable overtime intervals
 * @param intervalMinutes configured overtime interval
 * @param overtimeHourlyRate historical hourly rate including surcharge
 * @param shiftPrice historical shift price including surcharge
 * @param surchargePercentage surcharge captured at check-in
 * @param overtimeCharge total overtime amount
 * @param consumptionAmount total of delivered, uncharged order lines
 * @param consumptionLines historical order lines included in the total
 * @param pendingOrders count of orders not yet delivered
 * @param visitsThisMonth eligible monthly visits including the current stay
 * @param discountPercentage configured discount applied to lodging
 * @param discountAmount calculated lodging discount
 * @param appliedDeposit net reservation deposit credited to the charge
 * @param total final amount after discount and deposit
 * @param approximate false because all values are calculated by backend services
 */
public record CheckoutPreviewResponse(int stayId, String roomNumber, String roomType,
        String stayShiftCode, String stayShiftName, String plate, String anonymousCode,
        Instant checkInAt, Instant scheduledEndAt,
        Instant calculatedAt, int stayedMinutes, int graceMinutes, int overtimeMinutes,
        int overtimeIntervals, int intervalMinutes, BigDecimal overtimeHourlyRate,
        BigDecimal shiftPrice, BigDecimal surchargePercentage, BigDecimal overtimeCharge,
        BigDecimal consumptionAmount, List<CheckoutConsumptionLineResponse> consumptionLines,
        int pendingOrders, long visitsThisMonth, BigDecimal discountPercentage,
        BigDecimal discountAmount, BigDecimal appliedDeposit, BigDecimal total, boolean approximate) {
    /** Keeps preview lines immutable for callers. */
    public CheckoutPreviewResponse {
        consumptionLines = List.copyOf(consumptionLines);
    }

    /** Converts billing and order projections into the public preview shape.
     *
     * @param preview coordinated stay checkout preview
     * @return flat response consumed by the checkout screen
     */
    public static CheckoutPreviewResponse from(StayCheckoutPreview preview) {
        ChargePreview charge = preview.charge();
        List<CheckoutConsumptionLineResponse> lines = new ArrayList<>();
        for (CheckoutConsumptionLine line : preview.consumption().consumptionLines()) {
            lines.add(CheckoutConsumptionLineResponse.from(line));
        }
        return new CheckoutPreviewResponse(charge.stayId(), charge.roomNumber(), charge.roomType(),
                charge.stayShiftCode(), charge.stayShiftName(), charge.plate(), charge.anonymousCode(),
                charge.checkInAt(), charge.scheduledEndAt(),
                charge.calculatedAt(), charge.stayedMinutes(), charge.graceMinutes(), charge.overtimeMinutes(),
                charge.overtimeIntervals(), charge.intervalMinutes(), charge.overtimeHourlyRate(),
                charge.shiftPrice(), charge.surchargePercentage(), charge.overtimeCharge(),
                preview.consumption().consumptionAmount(), lines, preview.consumption().pendingOrders(),
                charge.visitCount(), charge.discountPercentage(), charge.discountAmount(),
                charge.appliedDeposit(), charge.total(), false);
    }
}