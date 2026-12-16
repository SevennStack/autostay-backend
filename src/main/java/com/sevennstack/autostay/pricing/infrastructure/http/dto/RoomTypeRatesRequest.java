package com.sevennstack.autostay.pricing.infrastructure.http.dto;

import com.sevennstack.autostay.pricing.domain.dto.PricingChanges;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record RoomTypeRatesRequest(
        @NotEmpty @Size(max = 4) List<@NotNull @Valid ShiftAmountRequest> rates,
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal hourlyAmount) {
    public PricingChanges toChanges(int roomTypeId) {
        return new PricingChanges(rates.stream().map(rate ->
                new PricingChanges.RateChange(roomTypeId, rate.stayShiftId(), rate.amount())).toList(),
                List.of(new PricingChanges.OvertimeRateChange(roomTypeId, hourlyAmount)), List.of());
    }
}
