package com.sevennstack.autostay.pricing.application.model;

import com.sevennstack.autostay.pricing.domain.dto.PricingOvertimeRate;
import com.sevennstack.autostay.pricing.domain.dto.PricingRate;
import com.sevennstack.autostay.pricing.domain.dto.PricingSurchargeDay;
import com.sevennstack.autostay.pricing.domain.dto.PricingStayShift;
import com.sevennstack.autostay.rooms.domain.dto.RoomType;
import java.util.List;

/** Groups the current pricing catalogs for administrative responses.
 *
 * @param roomTypes configured room types
 * @param stayShifts available stay shifts
 * @param rates effective base rates
 * @param overtime effective overtime rates
 * @param surchargeDays weekday surcharge percentages
 */
public record PricingAdminConfiguration(
        List<RoomType> roomTypes,
        List<PricingStayShift> stayShifts,
        List<PricingRate> rates,
        List<PricingOvertimeRate> overtime,
        List<PricingSurchargeDay> surchargeDays
) {
}