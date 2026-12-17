package com.sevennstack.autostay.reservations.infrastructure.http.dto;

import com.sevennstack.autostay.reservations.domain.dto.ReservationCancellationCommand;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Defines a manual reservation cancellation and its explicit refund choice.
 *
 * @param refundDeposit whether to return the deposit; false retains it
 * @param refundAmount amount to return, or omit to return the full remaining refundable amount
 * @param paymentMethodCode configured method used for the return
 * @param cashRegisterShiftId open register recording the refund
 */
public record ReservationCancelRequest(
        @NotNull Boolean refundDeposit,
        @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal refundAmount,
        @Size(max = 15) String paymentMethodCode,
        @Positive Integer cashRegisterShiftId
) {
    /** Converts validated HTTP values into the application command.
     *
     * @return typed cancellation command
     */
    public ReservationCancellationCommand toCommand() {
        return new ReservationCancellationCommand(Boolean.TRUE.equals(refundDeposit), refundAmount,
                paymentMethodCode, cashRegisterShiftId);
    }
}