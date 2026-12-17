package com.sevennstack.autostay.reservations.domain.dto;

import java.time.Instant;

/** Contains client-selected reservation details, excluding all server-calculated amounts.
 *
 * @param roomId requested room
 * @param stayShiftId requested stay schedule
 * @param expectedArrivalAt agreed arrival instant
 * @param licensePlate optional customer plate
 * @param anonymousCode optional customer code
 * @param paymentMethodCode method used for the required deposit
 * @param cashRegisterShiftId open register receiving the deposit
 */
public record ReservationCommand(int roomId, int stayShiftId, Instant expectedArrivalAt,
        String licensePlate, String anonymousCode, String paymentMethodCode, int cashRegisterShiftId) {
}