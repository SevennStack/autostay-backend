package com.sevennstack.autostay.stays.infrastructure.http.dto;

import com.sevennstack.autostay.stays.domain.dto.CheckOutCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Carries the chosen payment method and an optional partial-payment amount.
 *
 * @param paymentMethodCode configured method selected for this installment
 * @param paymentAmount optional amount for this installment; null settles the remaining balance
 */
public record CheckOutRequest(
        @NotBlank @Size(max = 15) @Schema(example = "CASH") String paymentMethodCode,
        @Positive @Digits(integer = 8, fraction = 2)
        @Schema(description = "Optional amount for this installment; if omitted, the remaining balance is paid.",
                example = "50.00", nullable = true) BigDecimal paymentAmount) {
    /** Converts the transport request into a typed checkout command. */
    public CheckOutCommand toCommand() {
        return new CheckOutCommand(paymentMethodCode, paymentAmount);
    }
}