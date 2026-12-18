package com.sevennstack.autostay.reservations.application.service;

import com.sevennstack.autostay.reservations.domain.dto.ReservationConfiguration;
import com.sevennstack.autostay.shared.domain.service.SystemConfigurationReader;
import java.time.Duration;
import org.springframework.stereotype.Service;

/** Loads global deposit and no-show settings for reservation use cases. */
@Service
public class ReservationConfigurationService {
    private static final String DEPOSIT_PERCENTAGE_KEY = "reservation_deposit_percentage";
    private static final String NO_SHOW_GRACE_PERIOD_MINUTES_KEY = "reservation_no_show_grace_period_minutes";

    private final SystemConfigurationReader configurationReader;

    /** Creates the reservation configuration service.
     *
     * @param configurationReader validated global configuration access
     */
    public ReservationConfigurationService(SystemConfigurationReader configurationReader) {
        this.configurationReader = configurationReader;
    }

    /** Returns the current deposit and no-show settings.
     *
     * @return configured reservation rules
     */
    public ReservationConfiguration getCurrentConfiguration() {
        // Resolve both reservation rules from the shared global configuration table.
        return new ReservationConfiguration(
                configurationReader.requirePercentage(DEPOSIT_PERCENTAGE_KEY),
                getNoShowGracePeriod());
    }

    /** Returns the current no-show grace period used by reservation operations and the room board.
     *
     * @return configured grace period
     */
    public Duration getNoShowGracePeriod() {
        int minutes = configurationReader.requirePositiveInteger(NO_SHOW_GRACE_PERIOD_MINUTES_KEY);
        return Duration.ofMinutes(minutes);
    }
}