package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Carries trusted backend values required to create a stay charge.
 *
 * @param stayId active stay to charge
 * @param checkOutAt server-generated check-out instant
 * @param cashRegisterShiftId open register assigned to the cashier
 * @param consumptionAmount backend-calculated consumption total
 * @param appliedDeposit backend-calculated reservation deposit to apply
 */
public record CreateChargeCommand(
        int stayId,
        Instant checkOutAt,
        int cashRegisterShiftId,
        BigDecimal consumptionAmount,
        BigDecimal appliedDeposit
) {
}