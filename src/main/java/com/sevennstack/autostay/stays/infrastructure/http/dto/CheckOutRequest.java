package com.sevennstack.autostay.stays.infrastructure.http.dto;

import com.sevennstack.autostay.stays.domain.dto.CheckOutCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Carries only the chosen payment method; amounts and checkout time are server-calculated. */
public record CheckOutRequest(
        @NotBlank @Size(max = 15) @Schema(example = "CASH") String paymentMethodCode) {
    /** Converts the transport request into a typed checkout command. */
    public CheckOutCommand toCommand() {
        return new CheckOutCommand(paymentMethodCode);
    }
}