package com.sevennstack.autostay.stays.application.model;

import com.sevennstack.autostay.billing.domain.dto.ChargeResult;
import com.sevennstack.autostay.stays.domain.enums.StayStatus;
import java.math.BigDecimal;
import java.time.Instant;

/** Returns the stay state, its charge, simulated receipt, and remaining balance.
 *
 * @param stayId stay identifier
 * @param roomId room assigned to the stay
 * @param status ACTIVE while a balance remains, otherwise COMPLETED
 * @param checkOutAt final checkout timestamp, or null while active
 * @param charge issued charge and its historical breakdown
 * @param paymentReceiptNumber latest simulated payment receipt, if one was recorded
 * @param balanceDue remaining unpaid charge balance
 */
public record StayCheckOutResult(int stayId, int roomId, StayStatus status, Instant checkOutAt,
        ChargeResult charge, String paymentReceiptNumber, BigDecimal balanceDue) {
}