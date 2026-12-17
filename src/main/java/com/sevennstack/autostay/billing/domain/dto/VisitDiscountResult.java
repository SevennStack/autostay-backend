package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.util.Objects;

/** Describes the monthly visit count and discount calculated for a stay.
 *
 * @param visitCount number of eligible visits, including the current stay
 * @param discountPercentage percentage applied to the lodging subtotal
 * @param discountAmount rounded monetary discount
 */
public record VisitDiscountResult(long visitCount, BigDecimal discountPercentage, BigDecimal discountAmount) {
    /** Validates the calculated discount result.
     *
     * @throws IllegalArgumentException if the visit count or amounts are invalid
     */
    public VisitDiscountResult {
        Objects.requireNonNull(discountPercentage, "discountPercentage must not be null");
        Objects.requireNonNull(discountAmount, "discountAmount must not be null");
        if (visitCount < 0) {
            throw new IllegalArgumentException("visitCount must not be negative");
        }
        if (discountPercentage.signum() < 0 || discountPercentage.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("discountPercentage must be between zero and one hundred");
        }
        if (discountAmount.signum() < 0) {
            throw new IllegalArgumentException("discountAmount must not be negative");
        }
    }
}