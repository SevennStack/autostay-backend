package com.sevennstack.autostay.reservations.infrastructure.http.dto;

import com.sevennstack.autostay.reservations.application.model.ReservationArrivalResult;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.stays.infrastructure.http.dto.CheckInResponse;

/** Defines the result of fulfilling a reservation as a linked active stay.
 *
 * @param reservation fulfilled reservation
 * @param stay created stay with its historical pricing details
 */
public record ReservationArrivalResponse(ReservationResponse reservation, CheckInResponse stay) {
    /** Converts a reservation arrival result into its HTTP representation.
     *
     * @param result fulfilled reservation and stay
     * @param actor authenticated response recipient
     * @return response payload
     */
    public static ReservationArrivalResponse from(ReservationArrivalResult result, AuthenticatedUser actor) {
        return new ReservationArrivalResponse(ReservationResponse.from(result.reservation(), actor),
                CheckInResponse.from(result.stay()));
    }
}