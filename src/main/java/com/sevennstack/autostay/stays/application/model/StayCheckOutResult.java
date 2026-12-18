package com.sevennstack.autostay.stays.application.model;

import com.sevennstack.autostay.billing.domain.dto.ChargeResult;
import com.sevennstack.autostay.stays.domain.enums.StayStatus;
import java.math.BigDecimal;
import java.time.Instant;

/** Returns the completed stay, its calculated charge, simulated receipt, and remaining balance. */
public record StayCheckOutResult(int stayId, int roomId, StayStatus status, Instant checkOutAt,
        ChargeResult charge, String paymentReceiptNumber, BigDecimal balanceDue) {
}