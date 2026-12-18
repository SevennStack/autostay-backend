package com.sevennstack.autostay.pricing.infrastructure.http.dto;

import com.sevennstack.autostay.pricing.domain.dto.PricingChanges;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;

/** Defines the complete pricing update accepted by the administration endpoint.
 *
 * @param rates base rates by room type and stay shift
 * @param overtime hourly overtime rates by room type
 * @param surchargeDays surcharge percentages by weekday
 */
public record AdminRatesUpdateRequest(
        @NotEmpty List<@NotNull @Valid RateUpdateRequest> rates,
        @NotEmpty List<@NotNull @Valid OvertimeRateUpdateRequest> overtime,
        @NotEmpty List<@NotNull @Valid SurchargeDayUpdateRequest> surchargeDays
) {
    /** Converts validated HTTP values to the domain update model.
     *
     * @return domain pricing changes
     */
    public PricingChanges toChanges() {
        List<PricingChanges.RateChange> rateChanges = new ArrayList<>();
        // Convert each base-rate request to its domain counterpart.
        for (RateUpdateRequest rate : rates) {
            rateChanges.add(rate.toChange());
        }

        List<PricingChanges.OvertimeRateChange> overtimeChanges = new ArrayList<>();
        // Convert each overtime-rate request.
        for (OvertimeRateUpdateRequest rate : overtime) {
            overtimeChanges.add(rate.toChange());
        }

        List<PricingChanges.SurchargeChange> surchargeChanges = new ArrayList<>();
        // Convert each weekday surcharge request.
        for (SurchargeDayUpdateRequest surchargeDay : surchargeDays) {
            surchargeChanges.add(surchargeDay.toChange());
        }

        // Freeze the lists so downstream code receives an immutable update.
        return new PricingChanges(List.copyOf(rateChanges), List.copyOf(overtimeChanges),
                List.copyOf(surchargeChanges));
    }
}
