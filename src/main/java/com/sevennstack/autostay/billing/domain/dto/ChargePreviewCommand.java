package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Carries server-owned values needed to calculate a read-only checkout preview.
 *
 * @param stayId active stay to preview
 * @param checkOutAt server-generated preview timestamp
 * @param consumptionAmount backend-calculated delivered-order total
 * @param appliedDeposit backend-calculated reservation deposit balance
 */
public record ChargePreviewCommand(int stayId, Instant checkOutAt,
        BigDecimal consumptionAmount, BigDecimal appliedDeposit) {
}