package com.sevennstack.autostay.pricing.domain.service;

import com.sevennstack.autostay.pricing.domain.dto.StayPriceBreakdown;
import com.sevennstack.autostay.pricing.domain.dto.StayPricingInput;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests stay price calculations, including overtime and configured surcharges.
 */
class StayPriceCalculatorTests {
    private final StayPriceCalculator calculator = new StayPriceCalculator();

    /**
     * Confirms that checkout at the end of the grace period has no overtime charge.
     */
    @Test
    void doesNotChargeOvertimeAtTheEndOfTheGracePeriod() {
        // Calculate the price for checkout ten minutes after the shift ends.
        StayPriceBreakdown breakdown = calculateAtMinutesAfterShiftEnd(10, "120.00", "40.00");

        // Confirm that the shift price is the full amount due.
        assertThat(breakdown.overtimeIntervals()).isZero();
        assertThat(breakdown.overtimeCharge()).isEqualByComparingTo("0.00");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("120.00");
    }

    /**
     * Confirms that checkout just after the grace period incurs one interval.
     */
    @Test
    void chargesOneOvertimeIntervalElevenMinutesAfterTheShiftEnds() {
        // Calculate the price for checkout eleven minutes after the shift ends.
        StayPriceBreakdown breakdown = calculateAtMinutesAfterShiftEnd(11, "120.00", "40.00");

        // Confirm that one overtime interval is added to the shift price.
        assertThat(breakdown.overtimeIntervals()).isEqualTo(1);
        assertThat(breakdown.overtimeCharge()).isEqualByComparingTo("10.00");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("130.00");
    }

    /**
     * Confirms that overtime is rounded up to the next interval.
     */
    @Test
    void roundsOvertimeUpToTheNextFifteenMinuteInterval() {
        // Calculate the price for checkout seventeen minutes after the shift ends.
        StayPriceBreakdown breakdown = calculateAtMinutesAfterShiftEnd(17, "120.00", "40.00");

        // Confirm that two intervals are charged for seventeen overtime minutes.
        assertThat(breakdown.overtimeIntervals()).isEqualTo(2);
        assertThat(breakdown.overtimeCharge()).isEqualByComparingTo("20.00");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("140.00");
    }

    /**
     * Confirms the expected charge for a stay forty minutes over its shift.
     */
    @Test
    void matchesTheAcceptanceScenarioForAStayFortyMinutesOverItsShift() {
        // Calculate the price for checkout forty minutes after the shift ends.
        StayPriceBreakdown breakdown = calculateAtMinutesAfterShiftEnd(40, "120.00", "40.00");

        // Confirm that three overtime intervals are charged.
        assertThat(breakdown.overtimeIntervals()).isEqualTo(3);
        assertThat(breakdown.overtimeCharge()).isEqualByComparingTo("30.00");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("150.00");
    }

    /**
     * Confirms that configured surcharge pricing remains based on the check-in day.
     */
    @Test
    void appliesConfiguredSurchargeFromSundayCheckInAcrossMidnight() {
        // Calculate a stay that starts Sunday and ends Monday with overtime.
        LocalDateTime checkIn = LocalDateTime.of(2026, 12, 13, 23, 0);
        StayPriceBreakdown breakdown = calculator.calculate(input(
                checkIn,
                checkIn.plusHours(3).plusMinutes(11),
                "120.00",
                "40.00"
        ));

        // Confirm that configured surcharge pricing applies to both rates.
        assertThat(breakdown.surchargeApplied()).isTrue();
        assertThat(breakdown.appliedShiftPrice()).isEqualByComparingTo("144.00");
        assertThat(breakdown.appliedOvertimeHourlyRate()).isEqualByComparingTo("48.00");
        assertThat(breakdown.overtimeCharge()).isEqualByComparingTo("12.00");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("156.00");
    }

    /**
     * Confirms that an unconfigured check-in day has no surcharge after midnight.
     */
    @Test
    void doesNotApplyConfiguredSurchargeToThursdayCheckInAcrossMidnight() {
        // Calculate a stay that starts Thursday and ends Friday within the grace period.
        LocalDateTime checkIn = LocalDateTime.of(2026, 12, 10, 23, 0);
        StayPriceBreakdown breakdown = calculator.calculate(input(
                checkIn,
                checkIn.plusHours(3).plusMinutes(10),
                "120.00",
                "40.00"
        ));

        // Confirm that no surcharge applies when the check-in day is not configured.
        assertThat(breakdown.surchargeApplied()).isFalse();
        assertThat(breakdown.appliedShiftPrice()).isEqualByComparingTo("120.00");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("120.00");
    }

    /**
     * Confirms that the surcharge can be configured for a day outside the usual weekend.
     */
    @Test
    void appliesSurchargeOnAnyConfiguredDay() {
        // Configure Thursday as a surcharge day and calculate a Thursday stay.
        LocalDateTime checkIn = LocalDateTime.of(2026, 12, 10, 10, 0);
        StayPriceBreakdown breakdown = calculator.calculate(input(
                checkIn,
                checkIn.plusHours(3),
                "120.00",
                "40.00",
                Set.of(DayOfWeek.THURSDAY)
        ));

        // Confirm that the surcharge uses the configured day and rate.
        assertThat(breakdown.surchargeApplied()).isTrue();
        assertThat(breakdown.appliedShiftPrice()).isEqualByComparingTo("144.00");
        assertThat(breakdown.appliedOvertimeHourlyRate()).isEqualByComparingTo("48.00");
    }

    /**
     * Confirms that an empty surcharge-day configuration applies no surcharge.
     */
    @Test
    void doesNotApplySurchargeWhenNoDaysAreConfigured() {
        // Pass an empty day set for a Sunday check-in.
        LocalDateTime checkIn = LocalDateTime.of(2026, 12, 13, 10, 0);
        StayPriceBreakdown breakdown = calculator.calculate(input(
                checkIn,
                checkIn.plusHours(3),
                "120.00",
                "40.00",
                Set.of()
        ));

        // Confirm that an empty configuration keeps the original prices.
        assertThat(breakdown.surchargeApplied()).isFalse();
        assertThat(breakdown.appliedShiftPrice()).isEqualByComparingTo("120.00");
        assertThat(breakdown.appliedOvertimeHourlyRate()).isEqualByComparingTo("40.00");
    }

    /**
     * Confirms that the overtime charge uses two decimal places and half-up rounding.
     */
    @Test
    void roundsCalculatedMoneyToTwoDecimalPlacesUsingHalfUp() {
        // Calculate overtime using a rate that produces a half-cent result.
        StayPriceBreakdown breakdown = calculateAtMinutesAfterShiftEnd(11, "120.00", "40.02");

        // Confirm that both the overtime charge and total are rounded correctly.
        assertThat(breakdown.overtimeCharge()).isEqualByComparingTo("10.01");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("130.01");
    }

    /**
     * Confirms that negative prices are rejected when creating the input.
     */
    @Test
    void rejectsNegativePrices() {
        // Use a negative shift price and check that input validation rejects it.
        LocalDateTime checkIn = LocalDateTime.of(2026, 12, 10, 10, 0);

        assertThatThrownBy(() -> input(checkIn, checkIn.plusHours(3), "-1.00", "40.00"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /**
     * Confirms that the calculator rejects a missing pricing input.
     */
    @Test
    void rejectsNullPricingInput() {
        // Check that the calculator reports the missing input clearly.
        assertThatThrownBy(() -> calculator.calculate(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("input must not be null");
    }

    /**
     * Confirms that the pricing input rejects a missing check-in time.
     */
    @Test
    void rejectsNullCheckIn() {
        // Check that the pricing input reports the missing check-in time clearly.
        assertThatThrownBy(() -> input(null, LocalDateTime.of(2026, 12, 10, 13, 0), "120.00", "40.00"))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("checkIn must not be null");
    }

    /**
     * Calculates a stay with checkout a given number of minutes after shift end.
     *
     * @param minutesAfterShiftEnd minutes after the shift ends
     * @param shiftPrice configured price for the shift
     * @param overtimeHourlyRate configured overtime price per hour
     * @return the calculated price breakdown
     */
    private StayPriceBreakdown calculateAtMinutesAfterShiftEnd(
            long minutesAfterShiftEnd,
            String shiftPrice,
            String overtimeHourlyRate
    ) {
        // Build a sample stay and calculate its price.
        LocalDateTime checkIn = LocalDateTime.of(2026, 12, 10, 10, 0);
        return calculator.calculate(input(
                checkIn,
                checkIn.plusHours(3).plusMinutes(minutesAfterShiftEnd),
                shiftPrice,
                overtimeHourlyRate
        ));
    }

    /**
     * Creates pricing input with the values used by these unit tests.
     *
     * @param checkIn local date and time when the stay begins
     * @param checkOut local date and time when the stay ends
     * @param shiftPrice configured price for the shift
     * @param overtimeHourlyRate configured overtime price per hour
     * @return validated pricing input
     */
    private StayPricingInput input(
            LocalDateTime checkIn,
            LocalDateTime checkOut,
            String shiftPrice,
            String overtimeHourlyRate
    ) {
        // Use the example surcharge days for the general test cases.
        Set<DayOfWeek> surchargeDays = Set.of(
                DayOfWeek.FRIDAY,
                DayOfWeek.SATURDAY,
                DayOfWeek.SUNDAY
        );
        return input(checkIn, checkOut, shiftPrice, overtimeHourlyRate, surchargeDays);
    }

    /**
     * Creates pricing input with the supplied surcharge-day configuration.
     *
     * @param checkIn local date and time when the stay begins
     * @param checkOut local date and time when the stay ends
     * @param shiftPrice configured price for the shift
     * @param overtimeHourlyRate configured overtime price per hour
     * @param surchargeDays configured days when the surcharge applies
     * @return validated pricing input
     */
    private StayPricingInput input(
            LocalDateTime checkIn,
            LocalDateTime checkOut,
            String shiftPrice,
            String overtimeHourlyRate,
            Set<DayOfWeek> surchargeDays
    ) {
        // Build the input with sample prices and the requested surcharge days.
        return new StayPricingInput(
                checkIn,
                checkOut,
                Duration.ofHours(3),
                new BigDecimal(shiftPrice),
                new BigDecimal(overtimeHourlyRate),
                Duration.ofMinutes(10),
                Duration.ofMinutes(15),
                surchargeDays,
                new BigDecimal("0.20")
        );
    }
}