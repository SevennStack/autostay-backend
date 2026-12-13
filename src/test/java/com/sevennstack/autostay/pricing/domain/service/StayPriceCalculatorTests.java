package com.sevennstack.autostay.pricing.domain.service;

import com.sevennstack.autostay.pricing.domain.dto.StayPriceBreakdown;
import com.sevennstack.autostay.pricing.domain.dto.StayPricingInput;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests stay price calculations, including overtime and weekend pricing.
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
     * Confirms that a Sunday check-in keeps weekend pricing after midnight.
     */
    @Test
    void appliesWeekendSurchargeFromSundayCheckInAcrossMidnight() {
        // Calculate a stay that starts Sunday and ends Monday with overtime.
        LocalDateTime checkIn = LocalDateTime.of(2026, 12, 13, 23, 0);
        StayPriceBreakdown breakdown = calculator.calculate(input(
                checkIn,
                checkIn.plusHours(3).plusMinutes(11),
                "120.00",
                "40.00"
        ));

        // Confirm that weekend pricing applies to both the shift and overtime.
        assertThat(breakdown.weekendSurchargeApplied()).isTrue();
        assertThat(breakdown.appliedShiftPrice()).isEqualByComparingTo("144.00");
        assertThat(breakdown.appliedOvertimeHourlyRate()).isEqualByComparingTo("48.00");
        assertThat(breakdown.overtimeCharge()).isEqualByComparingTo("12.00");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("156.00");
    }

    /**
     * Confirms that a Thursday check-in keeps weekday pricing after midnight.
     */
    @Test
    void doesNotApplyWeekendSurchargeToThursdayCheckInAcrossMidnight() {
        // Calculate a stay that starts Thursday and ends Friday within the grace period.
        LocalDateTime checkIn = LocalDateTime.of(2026, 12, 10, 23, 0);
        StayPriceBreakdown breakdown = calculator.calculate(input(
                checkIn,
                checkIn.plusHours(3).plusMinutes(10),
                "120.00",
                "40.00"
        ));

        // Confirm that the weekend surcharge does not apply to a Thursday check-in.
        assertThat(breakdown.weekendSurchargeApplied()).isFalse();
        assertThat(breakdown.appliedShiftPrice()).isEqualByComparingTo("120.00");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("120.00");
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
        // Use fixed sample durations and surcharge values for the test input.
        return new StayPricingInput(
                checkIn,
                checkOut,
                Duration.ofHours(3),
                new BigDecimal(shiftPrice),
                new BigDecimal(overtimeHourlyRate),
                Duration.ofMinutes(10),
                Duration.ofMinutes(15),
                new BigDecimal("0.20")
        );
    }
}