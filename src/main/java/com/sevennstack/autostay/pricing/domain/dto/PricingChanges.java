package com.sevennstack.autostay.pricing.domain.dto;

import java.math.BigDecimal;
import java.util.List;

/** Groups the pricing values submitted in an administrative update.
 *
 * @param rates base rates by room type and stay shift
 * @param overtime hourly overtime rates by room type
 * @param surchargeDays surcharge percentages by ISO weekday
 */
public record PricingChanges(
        List<RateChange> rates,
        List<OvertimeRateChange> overtime,
        List<SurchargeChange> surchargeDays
) {
    /** Describes a new base rate for a room type and stay shift.
     *
     * @param roomTypeId identifier of the room type
     * @param stayShiftId identifier of the stay shift
     * @param amount base price
     */
    public record RateChange(int roomTypeId, int stayShiftId, BigDecimal amount) {
    }

    /** Describes a new hourly overtime rate for a room type.
     *
     * @param roomTypeId identifier of the room type
     * @param hourlyAmount price per overtime hour
     */
    public record OvertimeRateChange(int roomTypeId, BigDecimal hourlyAmount) {
    }

    /** Describes the surcharge percentage for one ISO weekday.
     *
     * @param isoDay weekday numbered from 1 (Monday) to 7 (Sunday)
     * @param percentage surcharge percentage
     */
    public record SurchargeChange(int isoDay, BigDecimal percentage) {
    }
}