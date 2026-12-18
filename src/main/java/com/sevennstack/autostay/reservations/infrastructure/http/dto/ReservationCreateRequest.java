package com.sevennstack.autostay.reservations.infrastructure.http.dto;

import com.sevennstack.autostay.reservations.domain.dto.ReservationCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/** Defines a reservation request without client-supplied prices or deposit amounts.
 *
 * @param roomId requested room
 * @param stayShiftId requested stay schedule
 * @param expectedArrivalAt agreed arrival instant
 * @param licensePlate optional customer plate
 * @param anonymousCode optional anonymous customer code
 * @param paymentMethodCode configured method used for the deposit
 * @param cashRegisterShiftId open register receiving the deposit
 */
public record ReservationCreateRequest(
        @NotNull @Positive Integer roomId,
        @NotNull @Positive Integer stayShiftId,
        @NotNull Instant expectedArrivalAt,
        @Size(max = 10) String licensePlate,
        @Size(max = 12) String anonymousCode,
        @NotBlank @Size(max = 15) String paymentMethodCode,
        @NotNull @Positive Integer cashRegisterShiftId
) {
    /** Converts validated HTTP values into the application command.
     *
     * @return typed reservation command
     */
    public ReservationCommand toCommand() {
        return new ReservationCommand(roomId, stayShiftId, expectedArrivalAt, licensePlate,
                anonymousCode, paymentMethodCode, cashRegisterShiftId);
    }
}