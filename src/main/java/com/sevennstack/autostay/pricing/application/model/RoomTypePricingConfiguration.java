package com.sevennstack.autostay.pricing.application.model;

import com.sevennstack.autostay.pricing.domain.dto.PricingOvertimeRate;
import com.sevennstack.autostay.pricing.domain.dto.PricingRate;
import com.sevennstack.autostay.pricing.domain.dto.PricingStayShift;
import com.sevennstack.autostay.rooms.domain.dto.RoomType;
import java.util.List;

public record RoomTypePricingConfiguration(RoomType roomType, List<PricingStayShift> stayShifts,
        List<PricingRate> rates, PricingOvertimeRate overtime) {
}
