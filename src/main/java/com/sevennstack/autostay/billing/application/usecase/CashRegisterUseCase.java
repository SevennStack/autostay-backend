package com.sevennstack.autostay.billing.application.usecase;

import com.sevennstack.autostay.billing.domain.dto.CashRegisterDetails;
import com.sevennstack.autostay.billing.domain.dto.CashRegisterQuery;
import com.sevennstack.autostay.billing.domain.dto.CashRegisterSummary;
import com.sevennstack.autostay.billing.domain.dto.CashMovementSummary;
import com.sevennstack.autostay.billing.domain.dto.StaffShiftDetails;
import com.sevennstack.autostay.billing.domain.enums.CashRegisterStatus;
import com.sevennstack.autostay.billing.domain.repository.CashRegisterRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.service.AuditUserContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates opening, reconciliation, closing, and managerial reopening of cash registers. */
@Service
@Transactional(readOnly = true)
public class CashRegisterUseCase {
    private static final int CURRENCY_SCALE = 2;
    private static final int MAX_CURRENCY_PRECISION = 10;

    private final CashRegisterRepository cashRegisterRepository;
    private final AuditUserContext auditUserContext;
    private final Clock clock;

    /** Creates the cash-register use case.
     *
     * @param cashRegisterRepository persistence contract
     * @param auditUserContext transaction-local audit actor context
     * @param clock server clock
     */
    public CashRegisterUseCase(CashRegisterRepository cashRegisterRepository,
            AuditUserContext auditUserContext, Clock clock) {
        this.cashRegisterRepository = cashRegisterRepository;
        this.auditUserContext = auditUserContext;
        this.clock = clock;
    }

    /** Opens the authenticated receptionist's register for a configured staff shift.
     *
     * @param actor authenticated receptionist
     * @param staffShiftId configured staff-shift identifier
     * @param openingAmount initial cash float
     * @return newly opened register
     */
    @Transactional
    public CashRegisterDetails open(AuthenticatedUser actor, int staffShiftId, BigDecimal openingAmount) {
        requireReceptionist(actor);
        validateIdentifier(staffShiftId);
        BigDecimal normalizedOpeningAmount = normalizeAmount(openingAmount);

        // Locking the configured shift serializes attempts to open the same user/shift pair.
        if (!cashRegisterRepository.lockStaffShift(staffShiftId)) {
            throw new ResourceNotFoundException("staff_shift_not_found");
        }
        if (cashRegisterRepository.hasOpenShift(actor.userId(), staffShiftId)) {
            throw new ConflictException("cash_register_already_open");
        }

        auditUserContext.setCurrentUser(actor.userId());
        return cashRegisterRepository.create(actor.branchId(), actor.userId(), staffShiftId,
                clock.instant(), normalizedOpeningAmount);
    }

    /** Returns the authenticated receptionist's open register.
     *
     * @param actor authenticated receptionist
     * @return current register
     */
    public CashRegisterDetails getCurrent(AuthenticatedUser actor) {
        requireReceptionist(actor);
        Optional<CashRegisterDetails> currentRegister = cashRegisterRepository.findCurrent(
                actor.branchId(), actor.userId());
        if (currentRegister.isEmpty()) {
            throw new ResourceNotFoundException("cash_register_not_found");
        }
        return currentRegister.get();
    }

    /** Lists registers visible to reception or management at the actor's branch.
     *
     * @param actor authenticated receptionist or manager
     * @param query filters and page options
     * @return a page scoped to the actor's branch and permissions
     */
    public PageResult<CashRegisterDetails> list(AuthenticatedUser actor, CashRegisterQuery query) {
        requireBranchReader(actor);
        if (query == null) {
            throw new InvalidRequestException();
        }
        Integer userFilter = actor.role() == Role.RECEPTIONIST
                ? Integer.valueOf(actor.userId()) : query.userId();
        CashRegisterQuery scopedQuery = new CashRegisterQuery(userFilter, query.status(), query.page(),
                query.size(), query.sort(), query.direction());
        return cashRegisterRepository.findByBranch(actor.branchId(), scopedQuery);
    }

    /** Lists configured staff shifts for branch cash-register operations.
     *
     * @param actor authenticated receptionist or manager
     * @return configured shifts ordered by their start time
     */
    public List<StaffShiftDetails> listStaffShifts(AuthenticatedUser actor) {
        requireBranchReader(actor);
        return cashRegisterRepository.findStaffShifts();
    }

    /** Returns one register to its receptionist or a manager assigned to the same branch.
     *
     * @param actor authenticated receptionist or manager
     * @param id register identifier
     * @return requested register
     */
    public CashRegisterDetails get(AuthenticatedUser actor, int id) {
        CashRegisterDetails register = find(id);
        requireRegisterAccess(actor, register, true);
        return register;
    }

    /** Previews the expected cash for an open register without closing it.
     *
     * @param actor receptionist who owns the register or branch manager
     * @param id register identifier
     * @return opening float, cash payments, and expected total
     */
    public CashRegisterSummary previewClose(AuthenticatedUser actor, int id) {
        CashRegisterDetails register = find(id);
        requireRegisterAccess(actor, register, true);
        if (register.status() != CashRegisterStatus.OPEN) {
            throw new ConflictException("cash_register_not_open");
        }

        // Keep gross payments, refunds, and the net expected drawer amount visible to the client.
        CashMovementSummary movements = cashRegisterRepository.calculateCashMovements(id);
        return new CashRegisterSummary(register.id(), register.openedAt(), register.openingAmount(),
                movements.cashPayments(), movements.cashRefunds(), movements.expectedCash(),
                movements.paymentMethodBreakdown());
    }

    /** Closes an open register and stores the expected-versus-declared cash reconciliation.
     *
     * @param actor receptionist who owns the register or branch manager
     * @param id register identifier
     * @param declaredCash counted cash
     * @param closingComment explanation when the amounts differ
     * @return closed register with calculated difference
     */
    @Transactional
    public CashRegisterDetails close(AuthenticatedUser actor, int id, BigDecimal declaredCash,
            String closingComment) {
        validateIdentifier(id);
        BigDecimal normalizedDeclaredCash = normalizeAmount(declaredCash);
        CashRegisterDetails register = findForUpdate(id);
        requireRegisterAccess(actor, register, true);
        if (register.status() != CashRegisterStatus.OPEN) {
            throw new ConflictException("cash_register_not_open");
        }

        // The row lock blocks concurrent closes and payment writes that follow the same locking contract.
        BigDecimal expectedCash = cashRegisterRepository.calculateExpectedCash(id);
        String normalizedComment = trimToNull(closingComment);
        if (expectedCash.compareTo(normalizedDeclaredCash) != 0 && normalizedComment == null) {
            throw new InvalidRequestException("closing_comment_required_for_difference");
        }
        if (normalizedComment != null && normalizedComment.length() > 500) {
            throw new InvalidRequestException("closing_comment_too_long");
        }

        auditUserContext.setCurrentUser(actor.userId());
        return cashRegisterRepository.close(id, actor.userId(), clock.instant(), expectedCash,
                normalizedDeclaredCash, normalizedComment);
    }

    /** Reopens a closed register and records the preceding closing difference.
     *
     * @param actor authenticated branch manager
     * @param id register identifier
     * @param reason required reopening reason
     * @return reopened register
     */
    @Transactional
    public CashRegisterDetails reopen(AuthenticatedUser actor, int id, String reason) {
        requireManager(actor);
        validateIdentifier(id);
        String normalizedReason = trimToNull(reason);
        if (normalizedReason == null || normalizedReason.length() > 500) {
            throw new InvalidRequestException("invalid_reopening_reason");
        }

        CashRegisterDetails register = findForUpdate(id);
        requireRegisterAccess(actor, register, false);
        if (register.status() != CashRegisterStatus.CLOSED || register.difference() == null) {
            throw new ConflictException("cash_register_not_closed");
        }

        // Save the former closing difference before clearing the active closing snapshot.
        auditUserContext.setCurrentUser(actor.userId());
        cashRegisterRepository.addReopening(id, actor.userId(), clock.instant(), normalizedReason,
                register.difference());
        return cashRegisterRepository.reopen(id);
    }

    /** Finds a register or reports a stable not-found error. */
    private CashRegisterDetails find(int id) {
        validateIdentifier(id);
        Optional<CashRegisterDetails> register = cashRegisterRepository.findById(id);
        if (register.isEmpty()) {
            throw new ResourceNotFoundException("cash_register_not_found");
        }
        return register.get();
    }

    /** Locks a register row before a state-changing operation. */
    private CashRegisterDetails findForUpdate(int id) {
        Optional<CashRegisterDetails> register = cashRegisterRepository.findByIdForUpdate(id);
        if (register.isEmpty()) {
            throw new ResourceNotFoundException("cash_register_not_found");
        }
        return register.get();
    }

    /** Checks that the actor may read a register or perform a permitted close. */
    private void requireRegisterAccess(AuthenticatedUser actor, CashRegisterDetails register,
            boolean allowReceptionist) {
        if (actor == null || actor.branchId() == null || actor.branchId() != register.branchId()) {
            throw new ForbiddenException();
        }
        if (actor.role() == Role.MANAGER) {
            return;
        }
        if (allowReceptionist && actor.role() == Role.RECEPTIONIST
                && actor.userId() == register.userId()) {
            return;
        }
        throw new ForbiddenException();
    }

    /** Restricts register listing to reception and management actors with a branch. */
    private void requireBranchReader(AuthenticatedUser actor) {
        if (actor == null || actor.branchId() == null || actor.branchId() < 1
                || (actor.role() != Role.RECEPTIONIST && actor.role() != Role.MANAGER)) {
            throw new ForbiddenException();
        }
    }

    /** Restricts register creation to a receptionist assigned to a branch. */
    private void requireReceptionist(AuthenticatedUser actor) {
        if (actor == null || actor.role() != Role.RECEPTIONIST || actor.userId() < 1
                || actor.branchId() == null || actor.branchId() < 1) {
            throw new ForbiddenException();
        }
    }

    /** Restricts reopening to a manager assigned to a branch. */
    private void requireManager(AuthenticatedUser actor) {
        if (actor == null || actor.role() != Role.MANAGER || actor.userId() < 1
                || actor.branchId() == null || actor.branchId() < 1) {
            throw new ForbiddenException();
        }
    }

    /** Validates a positive database identifier. */
    private void validateIdentifier(int id) {
        if (id < 1) {
            throw new InvalidRequestException();
        }
    }

    /** Validates and normalizes a non-negative two-decimal currency amount. */
    private BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null || amount.signum() < 0) {
            throw new InvalidRequestException();
        }
        BigDecimal normalized;
        try {
            normalized = amount.setScale(CURRENCY_SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new InvalidRequestException();
        }
        if (normalized.precision() > MAX_CURRENCY_PRECISION) {
            throw new InvalidRequestException();
        }
        return normalized;
    }

    /** Trims optional text and converts blanks to null. */
    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }
}