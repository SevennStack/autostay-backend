package com.sevennstack.autostay.pricing.domain.dto;

import java.time.Duration;
import java.time.LocalTime;

/** Describes a stay shift and its resolved duration.
 *
 * @param id identifier of the shift
 * @param code unique shift code
 * @param name display name
 * @param duration length of the shift
 * @param startTime beginning of a scheduled shift, null for a duration-based shift
 * @param endTime closing time of a scheduled shift, null for a duration-based shift
 */
public record PricingStayShift(int id, String code, String name, Duration duration,
        LocalTime startTime, LocalTime endTime) {
}
