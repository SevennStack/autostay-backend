package com.sevennstack.autostay.pricing.domain.service;

import com.sevennstack.autostay.pricing.domain.dto.StayPriceBreakdown;
import com.sevennstack.autostay.pricing.domain.dto.StayPricingInput;

/** Defines the contract for calculating a stay price. */
public interface StayPriceCalculator {
    /** Calculates the shift price and any applicable overtime charge.
     *
     * @param input stay details and configured pricing values
     * @return the calculated price breakdown
     */
    StayPriceBreakdown calculate(StayPricingInput input);
}
