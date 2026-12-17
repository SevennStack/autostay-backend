package com.sevennstack.autostay.billing.domain.dto;

import com.sevennstack.autostay.billing.domain.enums.CashRegisterStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;

/** Holds the persisted cash-register shift and its closing reconciliation.
 *
 * @param id register identifier
 * @param branchId branch that owns the register
 * @param userId receptionist assigned to the register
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
public record CashRegisterDetails(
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
}