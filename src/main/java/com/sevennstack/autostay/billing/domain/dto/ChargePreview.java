package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Contains an authoritative checkout calculation without a persisted charge or receipt.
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
 * @param calculatedAt server-generated checkout preview timestamp
 * @param stayedMinutes elapsed time since check-in
 * @param graceMinutes configured overtime grace period
 * @param overtimeMinutes elapsed overtime duration
 * @param overtimeIntervals billable overtime intervals
 * @param intervalMinutes configured overtime interval
 * @param overtimeHourlyRate historical hourly rate including surcharge
 * @param shiftPrice historical shift price including surcharge
 * @param surchargePercentage surcharge captured at check-in
 * @param overtimeCharge total overtime amount
 * @param visitCount eligible monthly visits including the current stay
 * @param discountPercentage configured discount applied to lodging
 * @param discountAmount calculated lodging discount
 * @param appliedDeposit net reservation deposit credited to the charge
 * @param consumptionAmount backend-calculated delivered-order total
 * @param total final amount after discount and deposit
 */
public record ChargePreview(int stayId, String roomNumber, String roomType,
        String stayShiftCode, String stayShiftName, String plate, String anonymousCode,
        Instant checkInAt, Instant scheduledEndAt,
        Instant calculatedAt, int stayedMinutes, int graceMinutes, int overtimeMinutes,
        int overtimeIntervals, int intervalMinutes, BigDecimal overtimeHourlyRate,
        BigDecimal shiftPrice, BigDecimal surchargePercentage, BigDecimal overtimeCharge,
        long visitCount, BigDecimal discountPercentage, BigDecimal discountAmount,
        BigDecimal appliedDeposit, BigDecimal consumptionAmount, BigDecimal total) {
}