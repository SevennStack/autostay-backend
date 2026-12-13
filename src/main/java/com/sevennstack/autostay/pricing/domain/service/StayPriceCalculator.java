package com.sevennstack.autostay.pricing.domain.service;

import com.sevennstack.autostay.pricing.domain.dto.StayPriceBreakdown;
import com.sevennstack.autostay.pricing.domain.dto.StayPricingInput;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Calculates stay prices from the supplied stay details and pricing values.
 */
public class StayPriceCalculator {
    private static final int CURRENCY_SCALE = 2;
    private static final BigDecimal SECONDS_PER_HOUR = BigDecimal.valueOf(3600);

    /**
     * Calculates the shift price and any overtime charge for a stay.
     *
     * @param input stay details and configured pricing values
     * @return the calculated price and its breakdown
     */
    public StayPriceBreakdown calculate(StayPricingInput input) {
        // Reject a missing input before reading its values.
        Objects.requireNonNull(input, "input must not be null");

        // Use the check-in day to decide whether the weekend surcharge applies.
        boolean weekendSurchargeApplied = isWeekend(input.checkIn().getDayOfWeek());
        BigDecimal multiplier = BigDecimal.ONE;
        if (weekendSurchargeApplied) {
            multiplier = BigDecimal.ONE.add(input.weekendSurchargeRate());
        }

        // Apply the same surcharge to the shift price and overtime rate.
        BigDecimal shiftPrice = input.shiftPrice().multiply(multiplier)
                .setScale(CURRENCY_SCALE, RoundingMode.HALF_UP);
        BigDecimal overtimeHourlyRate = input.overtimeHourlyRate().multiply(multiplier);

        // Calculate how many overtime intervals and how much they cost.
        long overtimeIntervals = calculateOvertimeIntervals(input);
        BigDecimal overtimeCharge = calculateOvertimeCharge(input, overtimeHourlyRate, overtimeIntervals);

        // Return the applied rates together with the total price.
        return new StayPriceBreakdown(
                shiftPrice,
                overtimeHourlyRate.setScale(CURRENCY_SCALE, RoundingMode.HALF_UP),
                overtimeIntervals,
                overtimeCharge,
                shiftPrice.add(overtimeCharge),
                weekendSurchargeApplied
        );
    }

    /**
     * Counts overtime intervals, rounding any partial interval up.
     *
     * @param input stay details and configured pricing values
     * @return the number of overtime intervals to charge
     */
    private long calculateOvertimeIntervals(StayPricingInput input) {
        // Find when the shift and its grace period end.
        LocalDateTime shiftEnd = input.checkIn().plus(input.shiftDuration());
        LocalDateTime gracePeriodEnd = shiftEnd.plus(input.gracePeriod());

        // Do not charge overtime when checkout is within the grace period.
        if (!input.checkOut().isAfter(gracePeriodEnd)) {
            return 0;
        }

        // Count from the end of the shift and round a partial interval upward.
        Duration overtime = Duration.between(shiftEnd, input.checkOut());
        long intervals = overtime.dividedBy(input.overtimeInterval());
        Duration coveredOvertime = input.overtimeInterval().multipliedBy(intervals);
        if (coveredOvertime.compareTo(overtime) < 0) {
            intervals++;
        }
        return intervals;
    }

    /**
     * Calculates the charge for all overtime intervals.
     *
     * @param input stay details and configured pricing values
     * @param overtimeHourlyRate hourly rate after any surcharge
     * @param overtimeIntervals number of overtime intervals to charge
     * @return the overtime charge rounded to the currency scale
     */
    private BigDecimal calculateOvertimeCharge(
            StayPricingInput input,
            BigDecimal overtimeHourlyRate,
            long overtimeIntervals
    ) {
        // Return zero when the checkout does not incur overtime.
        if (overtimeIntervals == 0) {
            return BigDecimal.ZERO.setScale(CURRENCY_SCALE);
        }

        // Convert the intervals to seconds, then calculate their price.
        BigDecimal overtimeSeconds = durationInSeconds(input.overtimeInterval())
                .multiply(BigDecimal.valueOf(overtimeIntervals));
        return overtimeHourlyRate.multiply(overtimeSeconds)
                .divide(SECONDS_PER_HOUR, CURRENCY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Converts a duration to a decimal number of seconds.
     *
     * @param duration duration to convert
     * @return the duration in seconds, including any fractional second
     */
    private BigDecimal durationInSeconds(Duration duration) {
        return BigDecimal.valueOf(duration.getSeconds())
                .add(BigDecimal.valueOf(duration.getNano(), 9));
    }

    /**
     * Checks whether a day is part of the configured weekend period.
     *
     * @param dayOfWeek day to check
     * @return true for Friday, Saturday, or Sunday
     */
    private boolean isWeekend(DayOfWeek dayOfWeek) {
        return dayOfWeek == DayOfWeek.FRIDAY
                || dayOfWeek == DayOfWeek.SATURDAY
                || dayOfWeek == DayOfWeek.SUNDAY;
    }
}
