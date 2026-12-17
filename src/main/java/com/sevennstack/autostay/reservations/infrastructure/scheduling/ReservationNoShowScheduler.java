package com.sevennstack.autostay.reservations.infrastructure.scheduling;

import com.sevennstack.autostay.reservations.application.usecase.ReservationsUseCase;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Processes expired reservation arrivals independently of HTTP traffic. */
@Component
public class ReservationNoShowScheduler {
    private static final Logger LOGGER = LoggerFactory.getLogger(ReservationNoShowScheduler.class);
    private final ReservationsUseCase reservationsUseCase;

    /** Creates the no-show scheduler.
     *
     * @param reservationsUseCase transactional no-show processing contract
     */
    public ReservationNoShowScheduler(ReservationsUseCase reservationsUseCase) {
        this.reservationsUseCase = reservationsUseCase;
    }

    /** Processes a bounded batch of candidates, isolating failures per reservation. */
    @Scheduled(fixedDelayString = "${autostay.reservations.no-show.fixed-delay-ms:30000}")
    public void processExpiredReservations() {
        List<Integer> candidates = reservationsUseCase.findNoShowCandidates();
        for (Integer reservationId : candidates) {
            try {
                reservationsUseCase.processNoShow(reservationId);
            } catch (RuntimeException exception) {
                LOGGER.error("Unable to process reservation no-show for reservation {}", reservationId, exception);
            }
        }
    }
}