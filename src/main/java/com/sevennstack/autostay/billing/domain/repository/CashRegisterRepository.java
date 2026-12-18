package com.sevennstack.autostay.billing.domain.repository;

import com.sevennstack.autostay.billing.domain.dto.CashRegisterDetails;
import com.sevennstack.autostay.billing.domain.dto.CashRegisterQuery;
import com.sevennstack.autostay.billing.domain.dto.CashMovementSummary;
import com.sevennstack.autostay.billing.domain.dto.StaffShiftDetails;
import com.sevennstack.autostay.billing.domain.enums.CashRegisterStatus;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Defines persistence operations for cash-register shifts and reopenings. */
public interface CashRegisterRepository {
    /** Finds the authenticated user's open register at their branch.
     *
     * @param branchId branch to search
     * @param userId assigned receptionist
     * @return the open register, if present
     */
    Optional<CashRegisterDetails> findCurrent(int branchId, int userId);

    /** Lists branch registers with filters and database pagination.
     *
     * @param branchId branch to search
     * @param query filters and page options
     * @return matching page of registers
     */
    PageResult<CashRegisterDetails> findByBranch(int branchId, CashRegisterQuery query);

    /** Lists the configured staff shifts that can be used to open a register.
     *
     * @return configured staff shifts
     */
    List<StaffShiftDetails> findStaffShifts();

    /** Finds a register by identifier.
     *
     * @param id register identifier
     * @return the register, if present
     */
    Optional<CashRegisterDetails> findById(int id);

    /** Locks a configured staff shift to serialize concurrent openings for that shift.
     *
     * @param staffShiftId staff-shift identifier
     * @return true when the configured shift exists and is locked
     */
    boolean lockStaffShift(int staffShiftId);

    /** Checks whether a receptionist already has an open register for a staff shift.
     *
     * @param userId receptionist identifier
     * @param staffShiftId staff-shift identifier
     * @return true when an open register exists
     */
    boolean hasOpenShift(int userId, int staffShiftId);

    /** Creates an open register for the authenticated receptionist.
     *
     * @param branchId owning branch
     * @param userId assigned receptionist
     * @param staffShiftId configured staff shift
     * @param openedAt server-generated opening time
     * @param openingAmount initial cash float
     * @return created register
     */
    CashRegisterDetails create(int branchId, int userId, int staffShiftId, Instant openedAt,
            BigDecimal openingAmount);

    /** Locks a register row before closing, payment, or reopening operations.
     *
     * @param id register identifier
     * @return the locked register, if present
     */
    Optional<CashRegisterDetails> findByIdForUpdate(int id);

    /** Calculates opening cash plus valid cash payments for a register.
     *
     * @param cashRegisterShiftId register identifier
     * @return expected cash amount
     */
    BigDecimal calculateExpectedCash(int cashRegisterShiftId);

    /** Calculates cash payments, cash refunds, and expected drawer balance together.
     *
     * @param cashRegisterShiftId register identifier
     * @return gross cash movements and expected cash
     */
    CashMovementSummary calculateCashMovements(int cashRegisterShiftId);

    /** Stores the closing reconciliation.
     *
     * @param id register identifier
     * @param closedBy authenticated closer
     * @param closedAt server-generated closing time
     * @param expectedCash calculated cash
     * @param declaredCash counted cash
     * @param closingComment optional explanation of a difference
     * @return updated closed register
     */
    CashRegisterDetails close(int id, int closedBy, Instant closedAt, BigDecimal expectedCash,
            BigDecimal declaredCash, String closingComment);

    /** Adds an immutable reopening-history record.
     *
     * @param cashRegisterShiftId register being reopened
     * @param managerId authenticated manager
     * @param reopenedAt server-generated reopening time
     * @param reason required reopening reason
     * @param previousDifference difference from the preceding close
     */
    void addReopening(int cashRegisterShiftId, int managerId, Instant reopenedAt, String reason,
            BigDecimal previousDifference);

    /** Reopens a register and clears its current closing snapshot.
     *
     * @param id register identifier
     * @return updated open register
     */
    CashRegisterDetails reopen(int id);
}