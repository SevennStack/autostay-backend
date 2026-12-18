package com.sevennstack.autostay.billing.domain.dto;

import java.math.BigDecimal;

/** Returns the persisted payment, simulated receipt identifier, and updated target balance.
 *
 * @param payment persisted payment details
 * @param receiptNumber simulated payment receipt number
 * @param chargeReceiptNumber associated charge receipt, or null for a reservation payment
 * @param balanceDue remaining amount payable on the target
 */
public record PaymentResult(PaymentDetails payment, String receiptNumber,
        String chargeReceiptNumber, BigDecimal balanceDue) {
}