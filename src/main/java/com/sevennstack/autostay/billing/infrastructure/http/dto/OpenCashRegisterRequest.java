package com.sevennstack.autostay.billing.infrastructure.http.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** Defines the HTTP request for opening a staff-shift cash register.
 *
 * @param staffShiftId configured staff-shift identifier
 * @param openingAmount initial cash float
 */
public record OpenCashRegisterRequest(
        @NotNull @Positive Integer staffShiftId,
        @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal openingAmount
) {
}