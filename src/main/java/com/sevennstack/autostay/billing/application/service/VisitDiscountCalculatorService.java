package com.sevennstack.autostay.billing.application.service;

import com.sevennstack.autostay.billing.domain.dto.MonthlyVisitDiscountConfiguration;
import com.sevennstack.autostay.billing.domain.dto.VisitDiscountResult;
import com.sevennstack.autostay.billing.domain.service.VisitDiscountCalculator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import org.springframework.stereotype.Service;

/** Calculates the configured monthly visit discount for a lodging subtotal. */
@Service
public class VisitDiscountCalculatorService implements VisitDiscountCalculator {
    private static final int CURRENCY_SCALE = 2;
    private static final BigDecimal PERCENTAGE_BASE = BigDecimal.valueOf(100);

    /** Applies the configured percentage when the monthly visit threshold is reached.
     *
     * @param lodgingSubtotal shift price plus overtime, excluding consumption and deposits
     * @param visitCount eligible monthly visits including the current stay
     * @param configuration configured threshold and percentage
     * @return the visit count and applicable discount
     */
    @Override
    public VisitDiscountResult calculate(
            BigDecimal lodgingSubtotal, long visitCount, MonthlyVisitDiscountConfiguration configuration) {
        Objects.requireNonNull(lodgingSubtotal, "lodgingSubtotal must not be null");
        Objects.requireNonNull(configuration, "configuration must not be null");
        if (lodgingSubtotal.signum() < 0) {
            throw new IllegalArgumentException("lodgingSubtotal must not be negative");
        }
        if (visitCount < 0) {
            throw new IllegalArgumentException("visitCount must not be negative");
        }

        // Keep the result at zero until the configured inclusive threshold is reached.
        BigDecimal discountPercentage = BigDecimal.ZERO.setScale(CURRENCY_SCALE);
        BigDecimal discountAmount = BigDecimal.ZERO.setScale(CURRENCY_SCALE);
        if (visitCount >= configuration.minimumVisits()) {
            discountPercentage = configuration.discountPercentage();
            BigDecimal unroundedDiscount = lodgingSubtotal.multiply(discountPercentage);
            discountAmount = unroundedDiscount.divide(PERCENTAGE_BASE, CURRENCY_SCALE, RoundingMode.HALF_UP);
        }

        return new VisitDiscountResult(visitCount, discountPercentage, discountAmount);
    }
}