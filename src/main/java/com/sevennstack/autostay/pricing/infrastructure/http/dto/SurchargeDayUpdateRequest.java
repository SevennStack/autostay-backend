package com.sevennstack.autostay.pricing.infrastructure.http.dto;

import com.sevennstack.autostay.pricing.domain.dto.PricingChanges;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Defines a validated surcharge percentage update for one weekday.
 *
 * @param isoDay weekday numbered from 1 (Monday) to 7 (Sunday)
 * @param percentage new surcharge percentage
 */
public record SurchargeDayUpdateRequest(
        @NotNull @Min(1) @Max(7) Integer isoDay,
        @NotNull @DecimalMin("0.00") @DecimalMax("100.00") @Digits(integer = 3, fraction = 2) BigDecimal percentage
) {
    /** Converts this request to a domain surcharge change.
     *
     * @return corresponding domain change
     */
    public PricingChanges.SurchargeChange toChange() {
        return new PricingChanges.SurchargeChange(isoDay, percentage);
    }
}