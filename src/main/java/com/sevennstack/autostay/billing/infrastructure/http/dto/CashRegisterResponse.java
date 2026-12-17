package com.sevennstack.autostay.billing.infrastructure.http.dto;

import com.sevennstack.autostay.billing.domain.dto.CashRegisterDetails;
import com.sevennstack.autostay.billing.domain.enums.CashRegisterStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;

/** Defines the HTTP representation of a cash-register shift.
 *
 * @param id register identifier
 * @param branchId branch that owns the register
 * @param userId assigned receptionist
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
 */
public record CashRegisterResponse(
        int id,
        int branchId,
        int userId,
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
        String closingComment
) {
    /** Converts a persisted cash-register result into its HTTP representation.
     *
     * @param details register result
     * @return response payload
     */
    public static CashRegisterResponse from(CashRegisterDetails details) {
        return new CashRegisterResponse(details.id(), details.branchId(), details.userId(),
                details.staffShiftId(), details.staffShiftName(), details.shiftStart(), details.shiftEnd(),
                details.openedAt(), details.openingAmount(), details.status(), details.closedAt(),
                details.closedBy(), details.expectedCash(), details.declaredCash(), details.difference(),
                details.closingComment());
    }
}