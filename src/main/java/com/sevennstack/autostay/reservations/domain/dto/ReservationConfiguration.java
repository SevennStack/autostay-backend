package com.sevennstack.autostay.reservations.domain.dto;

import java.math.BigDecimal;
import java.time.Duration;

/** Holds global settings used by reservation deposits and no-show handling.
 *
 * @param depositPercentage configured deposit percentage
 * @param noShowGracePeriod configured wait after expected arrival
 */
public record ReservationConfiguration(BigDecimal depositPercentage, Duration noShowGracePeriod) {
    /** Validates the configured reservation rules. */
    public ReservationConfiguration {
        if (depositPercentage == null) {
            throw new NullPointerException("depositPercentage must not be null");
        }
        if (noShowGracePeriod == null) {
            throw new NullPointerException("noShowGracePeriod must not be null");
        }
        if (depositPercentage.signum() < 0 || depositPercentage.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("depositPercentage must be between zero and one hundred");
        }
        if (noShowGracePeriod.isZero() || noShowGracePeriod.isNegative()) {
            throw new IllegalArgumentException("noShowGracePeriod must be positive");
        }
    }
}