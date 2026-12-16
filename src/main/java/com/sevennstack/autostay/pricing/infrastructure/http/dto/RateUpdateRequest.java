package com.sevennstack.autostay.pricing.infrastructure.http.dto;

import com.sevennstack.autostay.pricing.domain.dto.PricingChanges;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** Defines a validated base-rate update.
 *
 * @param roomTypeId room type identifier
 * @param stayShiftId stay shift identifier
 * @param amount new base price
 */
public record RateUpdateRequest(
        @NotNull @Positive Integer roomTypeId,
        @NotNull @Positive Integer stayShiftId,
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal amount
) {
    /** Converts this request to a domain rate change.
     *
     * @return corresponding domain change
     */
    public PricingChanges.RateChange toChange() {
        return new PricingChanges.RateChange(roomTypeId, stayShiftId, amount);
    }
}