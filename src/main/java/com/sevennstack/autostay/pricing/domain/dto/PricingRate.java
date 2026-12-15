package com.sevennstack.autostay.pricing.domain.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Represents a base rate and the date from which it is effective.
 *
 * @param roomTypeId identifier of the room type
 * @param stayShiftId identifier of the stay shift
 * @param amount base price
 * @param validFrom first date on which the rate applies
 */
public record PricingRate(int roomTypeId, int stayShiftId, BigDecimal amount, LocalDate validFrom) {
}