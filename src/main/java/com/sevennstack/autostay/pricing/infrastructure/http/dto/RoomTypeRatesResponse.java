package com.sevennstack.autostay.pricing.infrastructure.http.dto;

import com.sevennstack.autostay.pricing.application.model.RoomTypePricingConfiguration;
import com.sevennstack.autostay.pricing.domain.dto.PricingOvertimeRate;
import com.sevennstack.autostay.pricing.domain.dto.PricingRate;
import com.sevennstack.autostay.rooms.domain.dto.RoomType;
import java.util.List;

public record RoomTypeRatesResponse(RoomType roomType, List<StayShiftResponse> stayShifts,
        List<PricingRate> rates, PricingOvertimeRate overtime) {
    public static RoomTypeRatesResponse from(RoomTypePricingConfiguration configuration) {
        return new RoomTypeRatesResponse(configuration.roomType(),
                configuration.stayShifts().stream().map(StayShiftResponse::from).toList(),
                configuration.rates(), configuration.overtime());
    }
}
