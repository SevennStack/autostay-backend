package com.sevennstack.autostay.stays.infrastructure.http.dto;

import com.sevennstack.autostay.stays.application.model.StayCheckOutResult;
import com.sevennstack.autostay.stays.domain.enums.StayStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

/** Exposes the completed stay, authoritative charge, and simulated payment receipt. */
public record CheckOutResponse(
        int stayId,
        int roomId,
        StayStatus status,
        Instant checkOutAt,
        ChargeSummaryResponse charge,
        @Schema(nullable = true, example = "PAY-0123456789ABCDEF") String paymentReceiptNumber,
        BigDecimal balanceDue) {
    /** Converts the checkout result into an HTTP response. */
    public static CheckOutResponse from(StayCheckOutResult result) {
        return new CheckOutResponse(result.stayId(), result.roomId(), result.status(), result.checkOutAt(),
                ChargeSummaryResponse.from(result.charge()), result.paymentReceiptNumber(), result.balanceDue());
    }
}