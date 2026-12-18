package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.CashPaymentMethodSummary;
import java.math.BigDecimal;

/** Exposes payment and refund totals grouped by configured method.
 *
 * @param code configured method code
 * @param name configured method name
 * @param isCash marks whether the method contributes to drawer cash
 * @param payments non-voided payment amount
 * @param refunds refunded amount
 */
public record CashPaymentMethodResponse(String code, String name, boolean isCash,
        BigDecimal payments, BigDecimal refunds) {
    /** Converts one method summary into its HTTP representation.
     *
     * @param summary calculated method totals
     * @return method response
     */
    public static CashPaymentMethodResponse from(CashPaymentMethodSummary summary) {
        return new CashPaymentMethodResponse(summary.code(), summary.name(), summary.isCash(),
                summary.payments(), summary.refunds());
    }
}