package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.PaymentCommand;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Defines the HTTP request for recording one payment installment.
 *
 * @param amount amount to collect; the payable balance is calculated by the backend
 * @param paymentMethodCode configured method code such as CASH, CARD, or TRANSFER
 * @param cashRegisterShiftId open register receiving the payment
 */
public record PaymentRequest(
        @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal amount,
        @NotBlank @Size(max = 15) String paymentMethodCode,
        @NotNull @Positive Integer cashRegisterShiftId
) {
    /** Converts validated HTTP values into the internal payment command.
     *
     * @return command used by the payment use case
     */
    public PaymentCommand toCommand() {
        return new PaymentCommand(amount, paymentMethodCode, cashRegisterShiftId);
    }
}