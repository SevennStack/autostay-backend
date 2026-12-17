package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;

/** Contains client-selected payment details; the payable balance is always loaded from storage.
 *
 * @param amount amount to collect
 * @param paymentMethodCode configured payment-method code
 * @param cashRegisterShiftId open register receiving the payment
 */
public record PaymentCommand(BigDecimal amount, String paymentMethodCode, int cashRegisterShiftId) {
}