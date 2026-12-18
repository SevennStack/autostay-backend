package com.sevennstack.autostay.reservations.application.model;

import com.sevennstack.autostay.reservations.domain.dto.ReservationDetails;
import com.sevennstack.autostay.stays.application.model.StayCheckInResult;

/** Holds the fulfilled reservation and the stay created for its arrival.
 *
 * @param reservation fulfilled reservation
 * @param stay created active stay linked to that reservation
 */
public record ReservationArrivalResult(ReservationDetails reservation, StayCheckInResult stay) {
}