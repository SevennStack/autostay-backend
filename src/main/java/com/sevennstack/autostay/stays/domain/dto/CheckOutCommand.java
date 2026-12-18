package com.sevennstack.autostay.stays.domain.dto;

import java.math.BigDecimal;

/** Carries one configured payment method and optional installment amount for checkout.
 *
 * @param paymentMethodCode configured method selected for this payment
 * @param paymentAmount optional amount to apply; omitted values settle the remaining balance
 */
public record CheckOutCommand(String paymentMethodCode, BigDecimal paymentAmount) {
}