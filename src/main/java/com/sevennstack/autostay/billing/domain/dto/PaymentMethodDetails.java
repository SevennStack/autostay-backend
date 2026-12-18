package com.sevennstack.autostay.billing.domain.dto;

/** Describes a configured payment method.
 *
 * @param id database identifier
 * @param code stable method code
 * @param name display name
 * @param isCash whether payments with this method contribute to expected cash
 */
public record PaymentMethodDetails(short id, String code, String name, boolean isCash) {
}