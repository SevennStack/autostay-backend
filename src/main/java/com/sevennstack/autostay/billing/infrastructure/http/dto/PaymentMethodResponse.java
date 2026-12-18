package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.PaymentMethodDetails;

/** Defines the public representation of a configured payment method.
 *
 * @param id database identifier
 * @param code stable method code used when recording a payment
 * @param name display name
 * @param isCash whether payments with this method contribute to cash reconciliation
 */
public record PaymentMethodResponse(short id, String code, String name, boolean isCash) {
    /** Converts a domain payment method to its HTTP representation.
     *
     * @param method configured payment method
     * @return public response payload
     */
    public static PaymentMethodResponse from(PaymentMethodDetails method) {
        return new PaymentMethodResponse(method.id(), method.code(), method.name(), method.isCash());
    }
}