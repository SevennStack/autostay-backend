package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.util.Objects;

/** Holds the configured monthly visit threshold and discount percentage.
 *
 * @param minimumVisits number of monthly visits required for the discount
 * @param discountPercentage configured discount percentage
 */
public record MonthlyVisitDiscountConfiguration(int minimumVisits, BigDecimal discountPercentage) {
    /** Validates the values loaded for the monthly visit discount.
     *
     * @throws IllegalArgumentException if the threshold or percentage is invalid
     */
    public MonthlyVisitDiscountConfiguration {
        Objects.requireNonNull(discountPercentage, "discountPercentage must not be null");
        if (minimumVisits < 1) {
            throw new IllegalArgumentException("minimumVisits must be greater than zero");
        }
        if (discountPercentage.signum() < 0 || discountPercentage.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("discountPercentage must be between zero and one hundred");
        }
    }
}