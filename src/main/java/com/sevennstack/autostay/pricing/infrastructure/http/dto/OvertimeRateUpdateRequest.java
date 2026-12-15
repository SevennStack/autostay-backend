package com.sevennstack.autostay.pricing.infrastructure.http.dto;

import com.sevennstack.autostay.pricing.domain.dto.PricingChanges;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** Defines a validated overtime-rate update.
 *
 * @param roomTypeId room type identifier
 * @param hourlyAmount new price per overtime hour
 */
public record OvertimeRateUpdateRequest(
        @NotNull @Positive Integer roomTypeId,
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal hourlyAmount
) {
    /** Converts this request to a domain overtime-rate change.
     *
     * @return corresponding domain change
     */
    public PricingChanges.OvertimeRateChange toChange() {
        return new PricingChanges.OvertimeRateChange(roomTypeId, hourlyAmount);
    }
}