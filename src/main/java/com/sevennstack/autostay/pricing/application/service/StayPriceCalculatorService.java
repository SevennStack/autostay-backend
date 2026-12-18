package com.sevennstack.autostay.pricing.application.service;

import com.sevennstack.autostay.pricing.domain.dto.StayPriceBreakdown;
import com.sevennstack.autostay.pricing.domain.dto.StayPricingInput;
import com.sevennstack.autostay.pricing.domain.service.StayPriceCalculator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;
import org.springframework.stereotype.Service;

/** Calculates configured stay prices and overtime charges. */
@Service
public class StayPriceCalculatorService implements StayPriceCalculator {
    private static final int CURRENCY_SCALE = 2;
    private static final BigDecimal SECONDS_PER_HOUR = BigDecimal.valueOf(3600);

    /** Applies the configured surcharge and calculates the final stay price.
     *
     * @param input stay details and configured pricing values
     * @return the calculated price breakdown
     */
    @Override
    public StayPriceBreakdown calculate(StayPricingInput input) {
        Objects.requireNonNull(input, "input must not be null");

        // Apply the configured surcharge to the base and overtime rates.
        boolean surchargeApplied = input.surchargeRate().signum() > 0;
        BigDecimal surchargeMultiplier = BigDecimal.ONE.add(input.surchargeRate());
        BigDecimal shiftPriceBeforeRounding = input.shiftPrice().multiply(surchargeMultiplier);
        BigDecimal shiftPrice = shiftPriceBeforeRounding.setScale(CURRENCY_SCALE, RoundingMode.HALF_UP);
        BigDecimal overtimeHourlyRate = input.overtimeHourlyRate().multiply(surchargeMultiplier);

        // Calculate overtime separately before adding it to the shift price.
        long overtimeIntervals = calculateOvertimeIntervals(input);
        BigDecimal overtimeCharge = calculateOvertimeCharge(
                overtimeHourlyRate, overtimeIntervals, input.overtimeInterval());
        BigDecimal roundedOvertimeHourlyRate = overtimeHourlyRate.setScale(CURRENCY_SCALE, RoundingMode.HALF_UP);
        BigDecimal totalPrice = shiftPrice.add(overtimeCharge);

        return new StayPriceBreakdown(
                shiftPrice,
                roundedOvertimeHourlyRate,
                overtimeIntervals,
                overtimeCharge,
                totalPrice,
                surchargeApplied
        );
    }

    /** Counts billable overtime intervals after the grace period.
     *
     * @param input stay details and configured pricing durations
     * @return number of configured overtime intervals to charge
     */
    private long calculateOvertimeIntervals(StayPricingInput input) {
        LocalDateTime checkIn = input.checkIn();
        LocalDateTime shiftEnd = checkIn.plus(input.shiftDuration());
        LocalDateTime gracePeriodEnd = shiftEnd.plus(input.gracePeriod());
        LocalDateTime checkOut = input.checkOut();
        if (!checkOut.isAfter(gracePeriodEnd)) {
            return 0;
        }

        // Round any overtime duration up to the next billing interval.
        Duration overtime = Duration.between(shiftEnd, checkOut);
        long intervals = overtime.dividedBy(input.overtimeInterval());
        Duration coveredOvertime = input.overtimeInterval().multipliedBy(intervals);
        if (coveredOvertime.compareTo(overtime) < 0) {
            intervals++;
        }
        return intervals;
    }

    /** Calculates the charge for the specified overtime intervals.
     *
     * @param overtimeHourlyRate hourly rate after any surcharge
     * @param overtimeIntervals number of billable intervals
     * @param overtimeInterval configured duration of each interval
     * @return rounded overtime charge
     */
    private BigDecimal calculateOvertimeCharge(
            BigDecimal overtimeHourlyRate, long overtimeIntervals, Duration overtimeInterval) {
        if (overtimeIntervals == 0) {
            return BigDecimal.ZERO.setScale(CURRENCY_SCALE);
        }

        // Convert each interval to its proportional hourly charge.
        BigDecimal overtimeSeconds = BigDecimal.valueOf(overtimeInterval.getSeconds())
                .multiply(BigDecimal.valueOf(overtimeIntervals));
        BigDecimal overtimeAmount = overtimeHourlyRate.multiply(overtimeSeconds);
        return overtimeAmount.divide(SECONDS_PER_HOUR, CURRENCY_SCALE, RoundingMode.HALF_UP);
    }
}