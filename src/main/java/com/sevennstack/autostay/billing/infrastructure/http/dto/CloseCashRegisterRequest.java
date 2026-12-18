package com.sevennstack.autostay.billing.infrastructure.http.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Defines the HTTP request for closing and reconciling a cash register.
 *
 * @param declaredCash amount counted by the cashier
 * @param closingComment explanation required when counted and expected cash differ
 */
public record CloseCashRegisterRequest(
        @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal declaredCash,
        @Size(max = 500) String closingComment
) {
}