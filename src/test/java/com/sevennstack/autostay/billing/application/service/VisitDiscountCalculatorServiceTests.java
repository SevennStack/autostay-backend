package com.sevennstack.autostay.billing.application.service;

import com.sevennstack.autostay.billing.domain.dto.MonthlyVisitDiscountConfiguration;
import com.sevennstack.autostay.billing.domain.dto.VisitDiscountResult;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies monthly visit discount eligibility, amounts, and validation. */
class VisitDiscountCalculatorServiceTests {
    private final VisitDiscountCalculatorService calculator = new VisitDiscountCalculatorService();

    /** Leaves the discount at zero before the configured threshold. */
    @Test
    void doesNotDiscountTheFourthVisit() {
        VisitDiscountResult result = calculator.calculate(
                new BigDecimal("150.00"), 4, new MonthlyVisitDiscountConfiguration(5, new BigDecimal("10")));

        // Confirm the threshold is inclusive from the fifth visit, not the fourth.
        assertThat(result.visitCount()).isEqualTo(4L);
        assertThat(result.discountPercentage()).isEqualByComparingTo("0.00");
        assertThat(result.discountAmount()).isEqualByComparingTo("0.00");
    }

    /** Applies the configured percentage starting at the fifth visit. */
    @Test
    void discountsTheFifthVisit() {
        VisitDiscountResult result = calculator.calculate(
                new BigDecimal("150.00"), 5, new MonthlyVisitDiscountConfiguration(5, new BigDecimal("10")));

        // Verify the percentage and amount are based on the lodging subtotal.
        assertThat(result.visitCount()).isEqualTo(5L);
        assertThat(result.discountPercentage()).isEqualByComparingTo("10.00");
        assertThat(result.discountAmount()).isEqualByComparingTo("15.00");
    }

    /** Continues applying the discount after the threshold is passed. */
    @Test
    void discountsVisitsAfterTheFifth() {
        VisitDiscountResult result = calculator.calculate(
                new BigDecimal("150.00"), 8, new MonthlyVisitDiscountConfiguration(5, new BigDecimal("10")));

        assertThat(result.visitCount()).isEqualTo(8L);
        assertThat(result.discountAmount()).isEqualByComparingTo("15.00");
    }

    /** Rounds monetary discounts to two decimals using half-up rounding. */
    @Test
    void roundsTheDiscountAmountToTwoDecimals() {
        VisitDiscountResult result = calculator.calculate(
                new BigDecimal("10.05"), 5, new MonthlyVisitDiscountConfiguration(5, new BigDecimal("10")));

        assertThat(result.discountAmount()).isEqualByComparingTo("1.01");
    }

    /** Rejects invalid thresholds and percentages read from configuration. */
    @Test
    void rejectsInvalidConfigurationValues() {
        assertInvalidConfiguration(0, new BigDecimal("10"));
        assertInvalidConfiguration(5, new BigDecimal("100.01"));
    }

    /** Rejects negative lodging amounts and visit counts. */
    @Test
    void rejectsNegativeCalculationInputs() {
        MonthlyVisitDiscountConfiguration configuration =
                new MonthlyVisitDiscountConfiguration(5, new BigDecimal("10"));

        assertInvalidCalculation(new BigDecimal("-1.00"), 5, configuration);
        assertInvalidCalculation(new BigDecimal("10.00"), -1, configuration);
    }

    /** Confirms that invalid discount configuration is rejected. */
    private void assertInvalidConfiguration(int minimumVisits, BigDecimal percentage) {
        IllegalArgumentException failure = null;
        try {
            new MonthlyVisitDiscountConfiguration(minimumVisits, percentage);
        } catch (IllegalArgumentException exception) {
            failure = exception;
        }
        assertThat(failure).isNotNull();
    }

    /** Confirms that invalid discount calculation input is rejected. */
    private void assertInvalidCalculation(BigDecimal lodgingAmount, long visitCount,
            MonthlyVisitDiscountConfiguration configuration) {
        IllegalArgumentException failure = null;
        try {
            calculator.calculate(lodgingAmount, visitCount, configuration);
        } catch (IllegalArgumentException exception) {
            failure = exception;
        }
        assertThat(failure).isNotNull();
    }
}