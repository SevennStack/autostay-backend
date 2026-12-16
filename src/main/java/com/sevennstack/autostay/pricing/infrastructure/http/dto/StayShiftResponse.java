package com.sevennstack.autostay.pricing.infrastructure.http.dto;

import com.sevennstack.autostay.pricing.domain.dto.PricingStayShift;
import java.time.LocalTime;

public record StayShiftResponse(int id, String code, String name, long durationMinutes,
        LocalTime startTime, LocalTime endTime) {
    public static StayShiftResponse from(PricingStayShift shift) {
        return new StayShiftResponse(shift.id(), shift.code(), shift.name(), shift.duration().toMinutes(),
                shift.startTime(), shift.endTime());
    }
}
