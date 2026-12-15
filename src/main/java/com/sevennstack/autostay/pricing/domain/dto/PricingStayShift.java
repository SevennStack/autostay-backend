package com.sevennstack.autostay.pricing.domain.dto;

import java.time.Duration;

/** Describes a stay shift and its resolved duration.
 *
 * @param id identifier of the shift
 * @param code unique shift code
 * @param name display name
 * @param duration length of the shift
 */
public record PricingStayShift(int id, String code, String name, Duration duration) {
}