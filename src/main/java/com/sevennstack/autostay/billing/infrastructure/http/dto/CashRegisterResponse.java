package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.CashRegisterDetails;
import com.sevennstack.autostay.billing.domain.dto.CashRegisterReopeningDetails;
import com.sevennstack.autostay.billing.domain.enums.CashRegisterStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** Defines the HTTP representation of a cash-register shift.
 *
 * @param id register identifier
 * @param branchId branch that owns the register
 * @param userId assigned receptionist
 * @param cashierName full name of the assigned receptionist
 * @param staffShiftId configured staff-shift identifier
 * @param staffShiftName configured staff-shift name
 * @param shiftStart configured shift start time
 * @param shiftEnd configured shift end time
 * @param openedAt opening timestamp
 * @param openingAmount initial cash float
 * @param status current register status
 * @param closedAt closing timestamp, or null while open
 * @param closedBy user who closed the register, or null while open
 * @param expectedCash expected cash at closing, or null while open
 * @param declaredCash counted cash at closing, or null while open
 * @param difference declared minus expected cash, or null while open
 * @param closingComment explanation of a closing difference
 * @param reopenings managerial reopening history, newest first
 */
public record CashRegisterResponse(
        int id,
        int branchId,
        int userId,
        String cashierName,
        int staffShiftId,
        String staffShiftName,
        LocalTime shiftStart,
        LocalTime shiftEnd,
        Instant openedAt,
        BigDecimal openingAmount,
        CashRegisterStatus status,
        Instant closedAt,
        Integer closedBy,
        BigDecimal expectedCash,
        BigDecimal declaredCash,
        BigDecimal difference,
        String closingComment,
        List<CashRegisterReopeningResponse> reopenings
) {
    /** Keeps reopening history immutable for callers. */
    public CashRegisterResponse {
        reopenings = List.copyOf(reopenings);
    }
    /** Converts a persisted cash-register result into its HTTP representation.
     *
     * @param details register result
     * @return response payload
     */
    public static CashRegisterResponse from(CashRegisterDetails details) {
        List<CashRegisterReopeningResponse> reopeningResponses = new ArrayList<>();
        for (CashRegisterReopeningDetails reopening : details.reopenings()) {
            reopeningResponses.add(CashRegisterReopeningResponse.from(reopening));
        }
        return new CashRegisterResponse(details.id(), details.branchId(), details.userId(), details.cashierName(),
                details.staffShiftId(), details.staffShiftName(), details.shiftStart(), details.shiftEnd(),
                details.openedAt(), details.openingAmount(), details.status(), details.closedAt(),
                details.closedBy(), details.expectedCash(), details.declaredCash(), details.difference(),
                details.closingComment(), reopeningResponses);
    }
}