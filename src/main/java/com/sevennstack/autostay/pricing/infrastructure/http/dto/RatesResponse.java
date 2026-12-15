package com.sevennstack.autostay.pricing.infrastructure.http.dto;

import com.sevennstack.autostay.pricing.application.model.PricingAdminConfiguration;
import com.sevennstack.autostay.pricing.domain.dto.PricingOvertimeRate;
import com.sevennstack.autostay.pricing.domain.dto.PricingRate;
import com.sevennstack.autostay.pricing.domain.dto.PricingSurchargeDay;
import com.sevennstack.autostay.rooms.domain.dto.RoomType;
import java.util.ArrayList;
import java.util.List;

/** Defines the pricing configuration returned to an administrator.
 *
 * @param roomTypes available room types
 * @param stayShifts available stay shifts
 * @param rates effective base rates
 * @param overtime effective overtime rates
 * @param surchargeDays weekday surcharge percentages
 */
public record RatesResponse(
        List<RoomType> roomTypes,
        List<StayShiftResponse> stayShifts,
        List<PricingRate> rates,
        List<PricingOvertimeRate> overtime,
        List<PricingSurchargeDay> surchargeDays
) {
    /** Maps the application configuration to the HTTP response model.
     *
     * @param configuration current pricing configuration
     * @return response with public shift details and configured rates
     */
    public static RatesResponse from(PricingAdminConfiguration configuration) {
        List<StayShiftResponse> shifts = new ArrayList<>();
        // Expose shift identity and names without returning internal duration fields.
        for (var shift : configuration.stayShifts()) {
            shifts.add(new StayShiftResponse(shift.id(), shift.code(), shift.name()));
        }

        List<PricingRate> rates = configuration.rates();
        List<PricingOvertimeRate> overtimeRates = configuration.overtime();
        List<PricingSurchargeDay> surchargeDays = configuration.surchargeDays();
        return new RatesResponse(configuration.roomTypes(), List.copyOf(shifts), rates, overtimeRates, surchargeDays);
    }

    /** Contains the public display fields for one stay shift.
     *
     * @param id shift identifier
     * @param code unique shift code
     * @param name display name
     */
    public record StayShiftResponse(int id, String code, String name) {
    }
}