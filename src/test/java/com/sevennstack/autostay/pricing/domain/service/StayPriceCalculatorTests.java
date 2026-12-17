package com.sevennstack.autostay.pricing.domain.service;

import com.sevennstack.autostay.pricing.application.service.StayPriceCalculatorService;
import com.sevennstack.autostay.pricing.domain.dto.StayPriceBreakdown;
import com.sevennstack.autostay.pricing.domain.dto.StayPricingInput;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies stay price calculations, surcharges, and input validation. */
class StayPriceCalculatorTests {
    private final StayPriceCalculator calculator = new StayPriceCalculatorService();

    /** Does not charge overtime when checkout is at the end of the grace period. */
    @Test
    void doesNotChargeOvertimeAtTheEndOfTheGracePeriod() {
        // Calculate a stay ending exactly ten minutes after the shift.
        StayPriceBreakdown breakdown = calculateAtMinutesAfterShiftEnd(10, "120.00", "40.00");

        // Confirm only the base shift price is charged.
        assertThat(breakdown.overtimeIntervals()).isZero();
        assertThat(breakdown.overtimeCharge()).isEqualByComparingTo("0.00");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("120.00");
    }

    /** Charges one interval when checkout is one minute past the grace period. */
    @Test
    void chargesOneOvertimeIntervalElevenMinutesAfterTheShiftEnds() {
        // Calculate a stay ending eleven minutes after the shift.
        StayPriceBreakdown breakdown = calculateAtMinutesAfterShiftEnd(11, "120.00", "40.00");

        // Confirm the minimum overtime interval is billed.
        assertThat(breakdown.overtimeIntervals()).isEqualTo(1);
        assertThat(breakdown.overtimeCharge()).isEqualByComparingTo("10.00");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("130.00");
    }

    /** Rounds any partial overtime interval up to the next fifteen minutes. */
    @Test
    void roundsOvertimeUpToTheNextFifteenMinuteInterval() {
        // Calculate a stay with seven minutes of billable overtime.
        StayPriceBreakdown breakdown = calculateAtMinutesAfterShiftEnd(17, "120.00", "40.00");

        // Confirm the partial interval is rounded up.
        assertThat(breakdown.overtimeIntervals()).isEqualTo(2);
        assertThat(breakdown.overtimeCharge()).isEqualByComparingTo("20.00");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("140.00");
    }

    /** Matches the acceptance example with forty minutes beyond the shift. */
    @Test
    void matchesTheAcceptanceScenarioForAStayFortyMinutesOverItsShift() {
        // Calculate the acceptance example using the configured hourly rate.
        StayPriceBreakdown breakdown = calculateAtMinutesAfterShiftEnd(40, "120.00", "40.00");

        // Verify the billed overtime and acceptance total.
        assertThat(breakdown.overtimeIntervals()).isEqualTo(3);
        assertThat(breakdown.overtimeCharge()).isEqualByComparingTo("30.00");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("150.00");
    }

    /** Applies the Sunday surcharge based on check-in when the stay crosses midnight. */
    @Test
    void appliesConfiguredSurchargeFromSundayCheckInAcrossMidnight() {
        LocalDateTime checkIn = LocalDateTime.of(2026, 12, 13, 23, 0);
        // Quote an overnight stay that begins on Sunday.
        StayPriceBreakdown breakdown = calculator.calculate(input(
                checkIn,
                checkIn.plusHours(3).plusMinutes(11),
                "120.00",
                "40.00"
        ));

        // Confirm the check-in day's surcharge applies to both configured rates.
        assertThat(breakdown.surchargeApplied()).isTrue();
        assertThat(breakdown.appliedShiftPrice()).isEqualByComparingTo("144.00");
        assertThat(breakdown.appliedOvertimeHourlyRate()).isEqualByComparingTo("48.00");
        assertThat(breakdown.overtimeCharge()).isEqualByComparingTo("12.00");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("156.00");
    }

    /** Does not apply a weekend surcharge to a Thursday check-in across midnight. */
    @Test
    void doesNotApplyConfiguredSurchargeToThursdayCheckInAcrossMidnight() {
        LocalDateTime checkIn = LocalDateTime.of(2026, 12, 10, 23, 0);
        // Quote an overnight stay that begins on Thursday.
        StayPriceBreakdown breakdown = calculator.calculate(input(
                checkIn,
                checkIn.plusHours(3).plusMinutes(10),
                "120.00",
                "40.00"
        ));

        // Confirm the check-in weekday determines the surcharge.
        assertThat(breakdown.surchargeApplied()).isFalse();
        assertThat(breakdown.appliedShiftPrice()).isEqualByComparingTo("120.00");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("120.00");
    }

    /** Applies a supplied surcharge to both the base and overtime rates. */
    @Test
    void appliesTheSuppliedSurchargeToBothRates() {
        LocalDateTime checkIn = LocalDateTime.of(2026, 12, 10, 10, 0);
        // Calculate with an explicit twenty-percent surcharge.
        StayPriceBreakdown breakdown = calculator.calculate(input(
                checkIn,
                checkIn.plusHours(3),
                "120.00",
                "40.00",
                "0.20"
        ));

        // Verify both configured rates include the surcharge.
        assertThat(breakdown.surchargeApplied()).isTrue();
        assertThat(breakdown.appliedShiftPrice()).isEqualByComparingTo("144.00");
        assertThat(breakdown.appliedOvertimeHourlyRate()).isEqualByComparingTo("48.00");
    }

    /** Leaves both rates unchanged when the configured surcharge is zero. */
    @Test
    void doesNotApplySurchargeWhenConfiguredPercentageIsZero() {
        LocalDateTime checkIn = LocalDateTime.of(2026, 12, 13, 10, 0);
        // Calculate with no surcharge despite the weekend check-in.
        StayPriceBreakdown breakdown = calculator.calculate(input(
                checkIn,
                checkIn.plusHours(3),
                "120.00",
                "40.00",
                "0.00"
        ));

        // Confirm the supplied zero percentage is respected.
        assertThat(breakdown.surchargeApplied()).isFalse();
        assertThat(breakdown.appliedShiftPrice()).isEqualByComparingTo("120.00");
        assertThat(breakdown.appliedOvertimeHourlyRate()).isEqualByComparingTo("40.00");
    }

    /** Rounds monetary results to two decimals using half-up rounding. */
    @Test
    void roundsCalculatedMoneyToTwoDecimalPlacesUsingHalfUp() {
        // Use a rate that produces a half-cent overtime result.
        StayPriceBreakdown breakdown = calculateAtMinutesAfterShiftEnd(11, "120.00", "40.02");

        // Confirm the overtime and total use half-up rounding.
        assertThat(breakdown.overtimeCharge()).isEqualByComparingTo("10.01");
        assertThat(breakdown.totalPrice()).isEqualByComparingTo("130.01");
    }

    /** Rejects a negative configured base price. */
    @Test
    void rejectsNegativePrices() {
        LocalDateTime checkIn = LocalDateTime.of(2026, 12, 10, 10, 0);

        // Attempt to construct pricing input with an invalid price.
        IllegalArgumentException failure = null;
        try {
            input(checkIn, checkIn.plusHours(3), "-1.00", "40.00");
        } catch (IllegalArgumentException exception) {
            failure = exception;
        }
        assertThat(failure).isNotNull();
    }

    /** Rejects a missing input before calculating a price. */
    @Test
    void rejectsNullPricingInput() {
        // Attempt a calculation without stay details.
        NullPointerException failure = null;
        try {
            calculator.calculate(null);
        } catch (NullPointerException exception) {
            failure = exception;
        }
        assertThat(failure).hasMessage("input must not be null");
    }

    /** Rejects a missing check-in time when creating calculation input. */
    @Test
    void rejectsNullCheckIn() {
        // Attempt to construct input without a check-in value.
        NullPointerException failure = null;
        try {
            input(null, LocalDateTime.of(2026, 12, 10, 13, 0), "120.00", "40.00");
        } catch (NullPointerException exception) {
            failure = exception;
        }
        assertThat(failure).hasMessage("checkIn must not be null");
    }

    /** Calculates a three-hour stay with a chosen overtime duration.
     *
     * @param minutesAfterShiftEnd minutes between shift end and checkout
     * @param shiftPrice configured base price
     * @param overtimeHourlyRate configured overtime hourly price
     * @return calculated price breakdown
     */
    private StayPriceBreakdown calculateAtMinutesAfterShiftEnd(
            long minutesAfterShiftEnd,
            String shiftPrice,
            String overtimeHourlyRate
    ) {
        LocalDateTime checkIn = LocalDateTime.of(2026, 12, 10, 10, 0);
        // Build a standard three-hour stay and calculate its price.
        return calculator.calculate(input(
                checkIn,
                checkIn.plusHours(3).plusMinutes(minutesAfterShiftEnd),
                shiftPrice,
                overtimeHourlyRate
        ));
    }

    /** Builds pricing input using the default surcharge for its check-in day.
     *
     * @param checkIn local check-in date and time
     * @param checkOut local check-out date and time
     * @param shiftPrice configured base price
     * @param overtimeHourlyRate configured overtime hourly price
     * @return validated calculation input
     */
    private StayPricingInput input(
            LocalDateTime checkIn,
            LocalDateTime checkOut,
            String shiftPrice,
            String overtimeHourlyRate
    ) {
        // Choose the weekend surcharge from the check-in weekday.
        String surchargeRate = checkIn != null
                && Set.of(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY).contains(checkIn.getDayOfWeek())
                ? "0.20" : "0.00";
        return input(checkIn, checkOut, shiftPrice, overtimeHourlyRate, surchargeRate);
    }

    /** Builds pricing input with an explicit surcharge percentage.
     *
     * @param checkIn local check-in date and time
     * @param checkOut local check-out date and time
     * @param shiftPrice configured base price
     * @param overtimeHourlyRate configured overtime hourly price
     * @param surchargeRate surcharge percentage as a fractional multiplier
     * @return validated calculation input
     */
    private StayPricingInput input(
            LocalDateTime checkIn,
            LocalDateTime checkOut,
            String shiftPrice,
            String overtimeHourlyRate,
            String surchargeRate
    ) {
        // Convert the supplied values to their domain types.
        return new StayPricingInput(
                checkIn,
                checkOut,
                Duration.ofHours(3),
                new BigDecimal(shiftPrice),
                new BigDecimal(overtimeHourlyRate),
                new BigDecimal(surchargeRate),
                Duration.ofMinutes(10),
                Duration.ofMinutes(15)
        );
    }
}