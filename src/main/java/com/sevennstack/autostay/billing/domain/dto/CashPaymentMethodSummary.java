package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;

/** Summarizes payments and refunds by configured method for one register.
 *
 * @param code configured method code
 * @param name configured method name
 * @param isCash marks whether the method contributes to drawer cash
 * @param payments non-voided payment amount
 * @param refunds refunded amount
 */
public record CashPaymentMethodSummary(String code, String name, boolean isCash,
        BigDecimal payments, BigDecimal refunds) {
}