package com.sevennstack.autostay.pricing.infrastructure.http.dto;

import com.sevennstack.autostay.pricing.domain.dto.PricingStayShift;
import java.time.LocalTime;

/** Exposes the configured duration or schedule used to select a stay shift.
 *
 * @param id database identifier
 * @param code stable shift code
 * @param name display name
 * @param durationMinutes fixed duration, null for a scheduled shift
 * @param startTime scheduled start, null for a fixed-duration shift
 * @param endTime scheduled end, null for a fixed-duration shift
 */
public record StayShiftResponse(int id, String code, String name, Integer durationMinutes,
        LocalTime startTime, LocalTime endTime) {
    /** Converts a domain shift into its API representation.
     *
     * @param shift configured stay shift
     * @return response with duration or scheduled hours
     */
    public static StayShiftResponse from(PricingStayShift shift) {
        Integer durationMinutes = null;
        if (shift.startTime() == null && shift.endTime() == null) {
            durationMinutes = Math.toIntExact(shift.duration().toMinutes());
        }
        // Keep scheduled shifts distinct from fixed-duration shifts in the API contract.
        return new StayShiftResponse(shift.id(), shift.code(), shift.name(), durationMinutes,
                shift.startTime(), shift.endTime());
    }
}
