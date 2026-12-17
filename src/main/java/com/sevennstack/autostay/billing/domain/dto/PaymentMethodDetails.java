package com.sevennstack.autostay.billing.domain.dto;

/** Identifies a configured payment method.
 *
 * @param id database identifier
 * @param code stable method code
 */
public record PaymentMethodDetails(short id, String code) {
}