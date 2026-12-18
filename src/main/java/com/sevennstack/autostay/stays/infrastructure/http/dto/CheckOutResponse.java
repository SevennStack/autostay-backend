package com.sevennstack.autostay.stays.infrastructure.http.dto;

import com.sevennstack.autostay.stays.application.model.StayCheckOutResult;
import com.sevennstack.autostay.stays.domain.enums.StayStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

/** Exposes checkout completion or a partial-payment result with its remaining balance.
 *
 * @param stayId stay identifier
 * @param roomId room assigned to the stay
 * @param status ACTIVE while a balance remains, otherwise COMPLETED
 * @param checkOutAt final checkout timestamp, null while active
 * @param charge issued charge and its historical breakdown
 * @param paymentReceiptNumber latest simulated payment receipt, if one was recorded
 * @param balanceDue remaining unpaid charge balance
 */
public record CheckOutResponse(
        int stayId,
        int roomId,
        StayStatus status,
        @Schema(nullable = true, description = "Null while the stay remains active due to an unpaid balance.")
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