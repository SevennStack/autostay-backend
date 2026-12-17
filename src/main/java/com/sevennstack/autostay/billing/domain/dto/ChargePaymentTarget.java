package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;

/** Holds the locked charge and stay state used to validate a charge payment.
 *
 * @param chargeId charge identifier
 * @param receiptNumber simulated charge receipt number
 * @param stayId associated stay identifier
 * @param branchId branch owning the stay's room
 * @param chargeStatus current charge status
 * @param stayStatus current stay status
 * @param total final charge total, including any applied deposit
 */
public record ChargePaymentTarget(int chargeId, String receiptNumber, int stayId, int branchId,
        String chargeStatus, String stayStatus, BigDecimal total) {
}