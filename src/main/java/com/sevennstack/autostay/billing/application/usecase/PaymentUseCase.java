package com.sevennstack.autostay.billing.application.usecase;

import com.sevennstack.autostay.billing.domain.dto.CashRegisterDetails;
import com.sevennstack.autostay.billing.domain.dto.ChargePaymentTarget;
import com.sevennstack.autostay.billing.domain.dto.PaymentCommand;
import com.sevennstack.autostay.billing.domain.dto.PaymentDetails;
import com.sevennstack.autostay.billing.domain.dto.PaymentDraft;
import com.sevennstack.autostay.billing.domain.dto.PaymentMethodDetails;
import com.sevennstack.autostay.billing.domain.dto.PaymentRefundCommand;
import com.sevennstack.autostay.billing.domain.dto.PaymentRefundResult;
import com.sevennstack.autostay.billing.domain.dto.PaymentResult;
import com.sevennstack.autostay.billing.domain.dto.RefundDetails;
import com.sevennstack.autostay.billing.domain.dto.RefundDraft;
import com.sevennstack.autostay.billing.domain.dto.ReservationPaymentTarget;
import com.sevennstack.autostay.billing.domain.enums.CashRegisterStatus;
import com.sevennstack.autostay.billing.domain.repository.CashRegisterRepository;
import com.sevennstack.autostay.billing.domain.repository.PaymentRepository;
import com.sevennstack.autostay.billing.domain.repository.RefundRepository;
import com.sevennstack.autostay.billing.domain.service.RefundReferenceGenerator;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.service.AuditUserContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates payment recording, refunds, balance calculation, and audited voiding. */
@Service
@Transactional(readOnly = true)
public class PaymentUseCase {
    private static final int CURRENCY_SCALE = 2;
    private static final int MAX_CURRENCY_PRECISION = 10;
    private static final int MAX_METHOD_CODE_LENGTH = 15;
    private static final String ISSUED_CHARGE_STATUS = "ISSUED";
    private static final String ACTIVE_STAY_STATUS = "ACTIVE";
    private static final String PENDING_RESERVATION_STATUS = "PENDING";
    private static final String FULFILLED_RESERVATION_STATUS = "FULFILLED";

    private final PaymentRepository paymentRepository;
    private final CashRegisterRepository cashRegisterRepository;
    private final RefundRepository refundRepository;
    private final RefundReferenceGenerator refundReferenceGenerator;
    private final AuditUserContext auditUserContext;
    private final Clock clock;

    /** Creates the payment use case with persistence, cash-register, audit, and clock contracts.
     *
     * @param paymentRepository payment persistence operations
     * @param cashRegisterRepository cash-register locking and lookup operations
     * @param refundRepository refund persistence operations
     * @param refundReferenceGenerator simulated refund reference generator
     * @param auditUserContext transaction-local audit actor context
     * @param clock server clock used to timestamp payments
     */
    public PaymentUseCase(PaymentRepository paymentRepository,
            CashRegisterRepository cashRegisterRepository, RefundRepository refundRepository,
            RefundReferenceGenerator refundReferenceGenerator, AuditUserContext auditUserContext, Clock clock) {
        this.paymentRepository = paymentRepository;
        this.cashRegisterRepository = cashRegisterRepository;
        this.refundRepository = refundRepository;
        this.refundReferenceGenerator = refundReferenceGenerator;
        this.auditUserContext = auditUserContext;
        this.clock = clock;
    }

    /** Returns configured payment methods to authorized operational roles.
     *
     * @param actor authenticated user requesting the catalog
     * @return configured payment methods
     */
    @Transactional(readOnly = true)
    public List<PaymentMethodDetails> listPaymentMethods(AuthenticatedUser actor) {
        requirePaymentMethodReader(actor);
        return paymentRepository.findPaymentMethods();
    }

    /** Records an installment against an issued charge.
     *
     * @param actor authenticated receptionist assigned to the open register
     * @param chargeId charge identifier
     * @param command amount, method, and receiving register
     * @return persisted payment, simulated receipt, charge receipt, and remaining balance
     */
    @Transactional
    public PaymentResult recordChargePayment(AuthenticatedUser actor, int chargeId, PaymentCommand command) {
        requireReceptionist(actor);
        validateIdentifier(chargeId, "charge_id_invalid");
        BigDecimal amount = normalizeAmount(commandAmount(command));

        // Lock the charge and stay before the register so concurrent installments serialize on one balance.
        ChargePaymentTarget target = findChargeForUpdate(chargeId);
        validateChargeTarget(target, actor, true);
        CashRegisterDetails register = findOpenRegisterForUpdate(command.cashRegisterShiftId());
        requireRegisterAccess(actor, register, false);

        PaymentMethodDetails method = findPaymentMethod(command.paymentMethodCode());
        BigDecimal balance = calculateBalance(target.total(), paymentRepository.sumPaymentsForCharge(chargeId));
        validatePaymentAmount(amount, balance);

        auditUserContext.setCurrentUser(actor.userId());
        PaymentDetails payment = paymentRepository.create(new PaymentDraft(chargeId, null, register.id(),
                method.id(), amount, null, actor.userId(), clock.instant()));
        BigDecimal balanceDue = calculateBalance(target.total(), paymentRepository.sumPaymentsForCharge(chargeId));
        return createResult(payment, target.receiptNumber(), balanceDue);
    }

    /** Reads the remaining balance without locking a charge for the optional checkout amount default.
     *
     * @param actor authenticated receptionist assigned to the charge's branch
     * @param chargeId charge identifier
     * @return balance after all non-voided payments
     */
    @Transactional(readOnly = true)
    public BigDecimal getChargeBalance(AuthenticatedUser actor, int chargeId) {
        requireReceptionist(actor);
        validateIdentifier(chargeId, "charge_id_invalid");
        Optional<ChargePaymentTarget> chargeTarget = paymentRepository.findCharge(chargeId);
        if (chargeTarget.isEmpty()) {
            throw new ResourceNotFoundException("charge_not_found");
        }
        ChargePaymentTarget target = chargeTarget.get();
        validateChargeTarget(target, actor, true);
        return calculateBalance(target.total(), paymentRepository.sumPaymentsForCharge(chargeId));
    }

    /** Records an installment against the pending reservation deposit.
     *
     * @param actor authenticated receptionist assigned to the open register
     * @param reservationId reservation identifier
     * @param command amount, method, and receiving register
     * @return persisted payment, simulated receipt, and remaining deposit balance
     */
    @Transactional
    public PaymentResult recordReservationPayment(AuthenticatedUser actor, int reservationId,
            PaymentCommand command) {
        requireReceptionist(actor);
        validateIdentifier(reservationId, "reservation_id_invalid");
        BigDecimal amount = normalizeAmount(commandAmount(command));

        // Lock the reservation before the register so concurrent deposit installments cannot overpay it.
        ReservationPaymentTarget target = findReservationForUpdate(reservationId);
        validateReservationTarget(target, actor, true);
        CashRegisterDetails register = findOpenRegisterForUpdate(command.cashRegisterShiftId());
        requireRegisterAccess(actor, register, false);

        PaymentMethodDetails method = findPaymentMethod(command.paymentMethodCode());
        BigDecimal balance = calculateBalance(target.depositAmount(),
                paymentRepository.sumPaymentsForReservation(reservationId));
        validatePaymentAmount(amount, balance);

        auditUserContext.setCurrentUser(actor.userId());
        PaymentDetails payment = paymentRepository.create(new PaymentDraft(null, reservationId,
                register.id(), method.id(), amount, null, actor.userId(), clock.instant()));
        BigDecimal balanceDue = calculateBalance(target.depositAmount(),
                paymentRepository.sumPaymentsForReservation(reservationId));
        return createResult(payment, null, balanceDue);
    }

    /** Records a full or partial return of a pending reservation deposit.
     *
     * @param actor authenticated receptionist assigned to the open register
     * @param reservationId reservation identifier
     * @param command amount, refund method, and receiving register
     * @return persisted refund movements and remaining refundable amount
     */
    @Transactional
    public PaymentRefundResult refundReservationDeposit(AuthenticatedUser actor, int reservationId,
            PaymentRefundCommand command) {
        requireReceptionist(actor);
        validateIdentifier(reservationId, "reservation_id_invalid");
        if (command == null) {
            throw new InvalidRequestException();
        }

        // Lock the reservation and register before original payments, matching existing Billing lock order.
        ReservationPaymentTarget target = findReservationForUpdate(reservationId);
        validateReservationTarget(target, actor, true);
        CashRegisterDetails register = findOpenRegisterForUpdate(command.cashRegisterShiftId());
        requireRegisterAccess(actor, register, false);
        PaymentMethodDetails method = findPaymentMethod(command.paymentMethodCode());
        List<PaymentDetails> payments = paymentRepository.findActivePaymentsForReservationForUpdate(reservationId);

        // Only the unreturned portion of each non-voided original payment can be refunded.
        List<RefundablePayment> refundablePayments = new ArrayList<>();
        BigDecimal refundableTotal = BigDecimal.ZERO.setScale(CURRENCY_SCALE);
        for (PaymentDetails payment : payments) {
            BigDecimal alreadyRefunded = refundRepository.sumRefundsForPayment(payment.paymentId());
            BigDecimal refundableAmount = payment.amount().subtract(alreadyRefunded)
                    .setScale(CURRENCY_SCALE, RoundingMode.UNNECESSARY);
            if (refundableAmount.signum() < 0) {
                throw new ConflictException("payment_refund_balance_inconsistent");
            }
            if (refundableAmount.signum() > 0) {
                refundablePayments.add(new RefundablePayment(payment, refundableAmount));
                refundableTotal = refundableTotal.add(refundableAmount);
            }
        }
        if (refundableTotal.signum() <= 0) {
            throw new ConflictException("reservation_deposit_not_refundable");
        }

        BigDecimal requestedAmount = command.amount() == null
                ? refundableTotal : normalizeAmount(command.amount());
        if (requestedAmount.compareTo(refundableTotal) > 0) {
            throw new InvalidRequestException("refund_exceeds_paid_amount");
        }

        // Split a requested refund across locked original payments without changing those payment rows.
        auditUserContext.setCurrentUser(actor.userId());
        List<RefundDetails> refunds = new ArrayList<>();
        BigDecimal remainingToRefund = requestedAmount;
        for (RefundablePayment refundablePayment : refundablePayments) {
            if (remainingToRefund.signum() == 0) {
                break;
            }
            BigDecimal amount = remainingToRefund.min(refundablePayment.remainingAmount());
            RefundDraft draft = new RefundDraft(refundablePayment.payment().paymentId(),
                    refundReferenceGenerator.generate(), register.id(), method.id(), amount,
                    actor.userId(), clock.instant());
            refunds.add(refundRepository.create(draft));
            remainingToRefund = remainingToRefund.subtract(amount);
        }
        if (remainingToRefund.signum() != 0) {
            throw new ConflictException("payment_refund_balance_inconsistent");
        }
        return new PaymentRefundResult(requestedAmount, refundableTotal.subtract(requestedAmount), refunds);
    }

    /** Returns the amount of an active reservation deposit still held by the business.
     *
     * @param actor authenticated receptionist assigned to the reservation's branch
     * @param reservationId reservation identifier
     * @return active payments less any existing refund movements
     */
    @Transactional
    public BigDecimal getRefundableReservationDeposit(AuthenticatedUser actor, int reservationId) {
        requireReceptionist(actor);
        validateIdentifier(reservationId, "reservation_id_invalid");
        ReservationPaymentTarget target = findReservationForUpdate(reservationId);
        validateReservationTarget(target, actor, true);
        List<PaymentDetails> payments = paymentRepository.findActivePaymentsForReservationForUpdate(reservationId);
        BigDecimal refundableTotal = BigDecimal.ZERO.setScale(CURRENCY_SCALE);
        for (PaymentDetails payment : payments) {
            BigDecimal alreadyRefunded = refundRepository.sumRefundsForPayment(payment.paymentId());
            BigDecimal refundableAmount = payment.amount().subtract(alreadyRefunded)
                    .setScale(CURRENCY_SCALE, RoundingMode.UNNECESSARY);
            if (refundableAmount.signum() < 0) {
                throw new ConflictException("payment_refund_balance_inconsistent");
            }
            refundableTotal = refundableTotal.add(refundableAmount);
        }
        return refundableTotal;
    }

    /** Returns the net deposit actually retained for a reservation fulfilled by check-in.
     *
     * @param actor authenticated receptionist assigned to the reservation's branch
     * @param reservationId fulfilled reservation identifier linked to the stay
     * @return non-voided reservation payments less all recorded refunds
     */
    @Transactional
    public BigDecimal getNetReservationDepositForCheckout(AuthenticatedUser actor, int reservationId) {
        requireReceptionist(actor);
        validateIdentifier(reservationId, "reservation_id_invalid");
        ReservationPaymentTarget target = findReservationForUpdate(reservationId);
        requireTargetBranch(target.branchId(), actor);
        if (!FULFILLED_RESERVATION_STATUS.equals(target.status())) {
            throw new ConflictException("reservation_not_fulfilled");
        }
        if (target.depositAmount() == null || target.depositAmount().signum() < 0) {
            throw new ConflictException("reservation_deposit_invalid");
        }

        // Lock active payments before calculating the net amount so concurrent refunds cannot race checkout.
        List<PaymentDetails> payments = paymentRepository.findActivePaymentsForReservationForUpdate(reservationId);
        BigDecimal netDeposit = BigDecimal.ZERO.setScale(CURRENCY_SCALE);
        for (PaymentDetails payment : payments) {
            BigDecimal alreadyRefunded = refundRepository.sumRefundsForPayment(payment.paymentId());
            BigDecimal remainingAmount = payment.amount().subtract(alreadyRefunded)
                    .setScale(CURRENCY_SCALE, RoundingMode.UNNECESSARY);
            if (remainingAmount.signum() < 0) {
                throw new ConflictException("payment_refund_balance_inconsistent");
            }
            netDeposit = netDeposit.add(remainingAmount);
        }
        if (netDeposit.compareTo(target.depositAmount()) > 0) {
            throw new ConflictException("reservation_deposit_balance_inconsistent");
        }
        return netDeposit;
    }

    /** Reads the net deposit for a checkout preview without acquiring write locks.
     *
     * @param actor authenticated receptionist assigned to the reservation's branch
     * @param reservationId fulfilled reservation identifier linked to the stay
     * @return non-voided reservation payments less recorded refunds
     */
    @Transactional(readOnly = true)
    public BigDecimal getNetReservationDepositForPreview(AuthenticatedUser actor, int reservationId) {
        requireReceptionist(actor);
        validateIdentifier(reservationId, "reservation_id_invalid");
        Optional<ReservationPaymentTarget> reservationTarget = paymentRepository.findReservation(reservationId);
        if (reservationTarget.isEmpty()) {
            throw new ResourceNotFoundException("reservation_not_found");
        }
        ReservationPaymentTarget target = reservationTarget.get();
        requireTargetBranch(target.branchId(), actor);
        if (!FULFILLED_RESERVATION_STATUS.equals(target.status())) {
            throw new ConflictException("reservation_not_fulfilled");
        }
        if (target.depositAmount() == null || target.depositAmount().signum() < 0) {
            throw new ConflictException("reservation_deposit_invalid");
        }

        BigDecimal netDeposit = paymentRepository.sumNetPaymentsForReservation(reservationId);
        if (netDeposit.signum() < 0 || netDeposit.compareTo(target.depositAmount()) > 0) {
            throw new ConflictException("reservation_deposit_balance_inconsistent");
        }
        return netDeposit;
    }

    /** Ensures a pending reservation still has its full required deposit collected.
     *
     * @param actor authenticated receptionist assigned to the reservation's branch
     * @param reservationId reservation identifier
     */
    @Transactional
    public void requireReservationDepositPaid(AuthenticatedUser actor, int reservationId) {
        requireReceptionist(actor);
        validateIdentifier(reservationId, "reservation_id_invalid");
        ReservationPaymentTarget target = findReservationForUpdate(reservationId);
        validateReservationTarget(target, actor, true);
        BigDecimal balance = calculateBalance(target.depositAmount(),
                paymentRepository.sumPaymentsForReservation(reservationId));
        if (balance.signum() > 0) {
            throw new ConflictException("reservation_deposit_not_paid");
        }
    }

    /** Returns the paid deposit for a reservation being processed by the no-show scheduler.
     *
     * @param reservationId reservation identifier already locked by its use case
     * @return amount of non-voided payments
     */
    @Transactional
    public BigDecimal getCollectedReservationDepositForNoShow(int reservationId) {
        validateIdentifier(reservationId, "reservation_id_invalid");
        ReservationPaymentTarget target = findReservationForUpdate(reservationId);
        if (!PENDING_RESERVATION_STATUS.equals(target.status())) {
            throw new ConflictException("reservation_not_pending");
        }
        return paymentRepository.sumPaymentsForReservation(reservationId);
    }

    /** Voids an existing payment without deleting its original row.
     *
     * @param actor authenticated receptionist or branch manager
     * @param paymentId payment identifier
     * @return updated payment state and restored target balance
     */
    @Transactional
    public PaymentResult voidPayment(AuthenticatedUser actor, int paymentId) {
        requireVoidOperator(actor);
        validateIdentifier(paymentId, "payment_id_invalid");

        PaymentDetails initialPayment = findPayment(paymentId);
        if (initialPayment.voided()) {
            throw new ConflictException("payment_already_voided");
        }

        // Resolve and lock the financial target first, matching the lock order used when recording payments.
        ChargePaymentTarget chargeTarget = null;
        ReservationPaymentTarget reservationTarget = null;
        if (initialPayment.chargeId() != null && initialPayment.reservationId() == null) {
            chargeTarget = findChargeForUpdate(initialPayment.chargeId());
            requireTargetBranch(chargeTarget.branchId(), actor);
        } else if (initialPayment.reservationId() != null && initialPayment.chargeId() == null) {
            reservationTarget = findReservationForUpdate(initialPayment.reservationId());
            requireTargetBranch(reservationTarget.branchId(), actor);
            if (!PENDING_RESERVATION_STATUS.equals(reservationTarget.status())) {
                throw new ConflictException("payment_target_not_payable");
            }
        } else {
            throw new ConflictException("payment_target_invalid");
        }

        CashRegisterDetails register = findOpenRegisterForUpdate(initialPayment.cashRegisterShiftId());
        requireRegisterAccess(actor, register, true);

        Optional<PaymentDetails> lockedPaymentResult = paymentRepository.findByIdForUpdate(paymentId);
        if (lockedPaymentResult.isEmpty()) {
            throw new ResourceNotFoundException("payment_not_found");
        }
        PaymentDetails lockedPayment = lockedPaymentResult.get();
        if (lockedPayment.voided()) {
            throw new ConflictException("payment_already_voided");
        }
        if (refundRepository.sumRefundsForPayment(paymentId).signum() > 0) {
            throw new ConflictException("payment_has_refunds");
        }
        // Establish the audit actor before the trigger observes the payment update.
        auditUserContext.setCurrentUser(actor.userId());
        if (!paymentRepository.voidPayment(paymentId)) {
            throw new ConflictException("payment_already_voided");
        }

        PaymentDetails voidedPayment = findPayment(paymentId);
        BigDecimal balanceDue;
        String chargeReceiptNumber = null;
        if (chargeTarget != null) {
            balanceDue = calculateBalance(chargeTarget.total(),
                    paymentRepository.sumPaymentsForCharge(chargeTarget.chargeId()));
            chargeReceiptNumber = chargeTarget.receiptNumber();
        } else {
            balanceDue = calculateBalance(reservationTarget.depositAmount(),
                    paymentRepository.sumPaymentsForReservation(reservationTarget.reservationId()));
        }
        return createResult(voidedPayment, chargeReceiptNumber, balanceDue);
    }

    /** Loads and locks an issued charge target.
     *
     * @param chargeId charge identifier
     * @return locked charge target
     */
    private ChargePaymentTarget findChargeForUpdate(int chargeId) {
        Optional<ChargePaymentTarget> target = paymentRepository.findChargeForUpdate(chargeId);
        if (target.isEmpty()) {
            throw new ResourceNotFoundException("charge_not_found");
        }
        return target.get();
    }

    /** Loads and locks a reservation target.
     *
     * @param reservationId reservation identifier
     * @return locked reservation target
     */
    private ReservationPaymentTarget findReservationForUpdate(int reservationId) {
        Optional<ReservationPaymentTarget> target = paymentRepository.findReservationForUpdate(reservationId);
        if (target.isEmpty()) {
            throw new ResourceNotFoundException("reservation_not_found");
        }
        return target.get();
    }

    /** Validates that a charge is issued, active, and belongs to the actor's branch.
     *
     * @param target locked charge context
     * @param actor authenticated actor
     * @param requirePayableState whether the target must remain payable
     */
    private void validateChargeTarget(ChargePaymentTarget target, AuthenticatedUser actor,
            boolean requirePayableState) {
        requireTargetBranch(target.branchId(), actor);
        if (requirePayableState && (!ISSUED_CHARGE_STATUS.equals(target.chargeStatus())
                || !ACTIVE_STAY_STATUS.equals(target.stayStatus()))) {
            throw new ConflictException("charge_not_payable");
        }
        if (target.total() == null || target.total().signum() < 0) {
            throw new ConflictException("charge_total_invalid");
        }
    }

    /** Validates that a reservation is pending and belongs to the actor's branch.
     *
     * @param target locked reservation context
     * @param actor authenticated actor
     * @param requirePayableState whether the target must remain payable
     */
    private void validateReservationTarget(ReservationPaymentTarget target, AuthenticatedUser actor,
            boolean requirePayableState) {
        requireTargetBranch(target.branchId(), actor);
        if (requirePayableState && !PENDING_RESERVATION_STATUS.equals(target.status())) {
            throw new ConflictException("reservation_not_payable");
        }
        if (target.depositAmount() == null || target.depositAmount().signum() < 0) {
            throw new ConflictException("reservation_deposit_invalid");
        }
    }

    /** Locks a register and returns it only when it exists.
     *
     * @param cashRegisterShiftId register identifier
     * @return locked register details
     */
    private CashRegisterDetails findOpenRegisterForUpdate(int cashRegisterShiftId) {
        validateIdentifier(cashRegisterShiftId, "cash_register_shift_id_invalid");
        Optional<CashRegisterDetails> register = cashRegisterRepository.findByIdForUpdate(cashRegisterShiftId);
        if (register.isEmpty()) {
            throw new ResourceNotFoundException("cash_register_not_found");
        }
        if (register.get().status() != CashRegisterStatus.OPEN) {
            throw new ConflictException("cash_register_shift_not_open");
        }
        return register.get();
    }

    /** Checks access to the locked register and branch.
     *
     * @param actor authenticated actor
     * @param register locked register
     * @param allowManager whether a branch manager may void a payment
     */
    private void requireRegisterAccess(AuthenticatedUser actor, CashRegisterDetails register,
            boolean allowManager) {
        requireTargetBranch(register.branchId(), actor);
        if (actor.role() == Role.RECEPTIONIST && actor.userId() == register.userId()) {
            return;
        }
        if (allowManager && actor.role() == Role.MANAGER) {
            return;
        }
        throw new ForbiddenException();
    }

    /** Checks that the locked financial target belongs to the authenticated actor's branch.
     *
     * @param branchId target branch
     * @param actor authenticated actor
     */
    private void requireTargetBranch(int branchId, AuthenticatedUser actor) {
        if (actor.branchId() == null || actor.branchId() != branchId) {
            throw new ForbiddenException();
        }
    }

    /** Loads a configured payment method or rejects unsupported method codes.
     *
     * @param methodCode requested code
     * @return configured method
     */
    private PaymentMethodDetails findPaymentMethod(String methodCode) {
        String normalizedCode = normalizeMethodCode(methodCode);
        Optional<PaymentMethodDetails> method = paymentRepository.findPaymentMethod(normalizedCode);
        if (method.isEmpty()) {
            throw new InvalidRequestException("payment_method_not_supported");
        }
        return method.get();
    }

    /** Loads a payment or reports a stable not-found error.
     *
     * @param paymentId payment identifier
     * @return persisted payment
     */
    private PaymentDetails findPayment(int paymentId) {
        Optional<PaymentDetails> payment = paymentRepository.findById(paymentId);
        if (payment.isEmpty()) {
            throw new ResourceNotFoundException("payment_not_found");
        }
        return payment.get();
    }

    /** Calculates a nonnegative amount remaining on a target.
     *
     * @param total authoritative payable amount
     * @param paidAmount sum of non-voided payments
     * @return amount still due
     */
    private BigDecimal calculateBalance(BigDecimal total, BigDecimal paidAmount) {
        if (total == null || paidAmount == null || total.signum() < 0 || paidAmount.signum() < 0) {
            throw new ConflictException("payment_balance_invalid");
        }
        BigDecimal normalizedTotal = total.setScale(CURRENCY_SCALE, RoundingMode.UNNECESSARY);
        BigDecimal normalizedPaid = paidAmount.setScale(CURRENCY_SCALE, RoundingMode.UNNECESSARY);
        if (normalizedPaid.compareTo(normalizedTotal) > 0) {
            throw new ConflictException("payment_balance_inconsistent");
        }
        return normalizedTotal.subtract(normalizedPaid);
    }

    /** Rejects a payment amount that exceeds the database-derived balance.
     *
     * @param amount normalized requested amount
     * @param balance current authoritative balance
     */
    private void validatePaymentAmount(BigDecimal amount, BigDecimal balance) {
        if (balance.signum() == 0) {
            throw new ConflictException("payment_target_already_paid");
        }
        if (amount.compareTo(balance) > 0) {
            throw new InvalidRequestException("payment_exceeds_balance");
        }
    }

    /** Validates and normalizes a monetary amount for NUMERIC(10, 2).
     *
     * @param amount requested amount
     * @return normalized amount
     */
    private BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new InvalidRequestException("payment_amount_invalid");
        }
        BigDecimal normalized;
        try {
            normalized = amount.setScale(CURRENCY_SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new InvalidRequestException("payment_amount_invalid");
        }
        if (normalized.precision() > MAX_CURRENCY_PRECISION) {
            throw new InvalidRequestException("payment_amount_invalid");
        }
        return normalized;
    }

    /** Normalizes a method code without trusting client-provided labels.
     *
     * @param methodCode requested payment-method code
     * @return normalized stable code
     */
    private String normalizeMethodCode(String methodCode) {
        if (methodCode == null) {
            throw new InvalidRequestException("payment_method_not_supported");
        }
        String normalized = methodCode.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.length() > MAX_METHOD_CODE_LENGTH) {
            throw new InvalidRequestException("payment_method_not_supported");
        }
        return normalized;
    }

    /** Restricts payment-method catalog access to administrators, managers, and receptionists.
     *
     * @param actor authenticated user to check
     */
    private void requirePaymentMethodReader(AuthenticatedUser actor) {
        if (actor == null || actor.userId() < 1) {
            throw new ForbiddenException();
        }
        Role role = actor.role();
        boolean canReadCatalog = role == Role.ADMINISTRATOR || role == Role.MANAGER || role == Role.RECEPTIONIST;
        if (!canReadCatalog) {
            throw new ForbiddenException();
        }
    }

    /** Validates that the actor is a receptionist with a branch assignment.
     *
     * @param actor authenticated actor
     */
    private void requireReceptionist(AuthenticatedUser actor) {
        if (actor == null || actor.userId() < 1 || actor.role() != Role.RECEPTIONIST
                || actor.branchId() == null || actor.branchId() < 1) {
            throw new ForbiddenException();
        }
    }

    /** Validates that the actor may void payments in their branch.
     *
     * @param actor authenticated actor
     */
    private void requireVoidOperator(AuthenticatedUser actor) {
        if (actor == null || actor.userId() < 1 || actor.branchId() == null || actor.branchId() < 1
                || (actor.role() != Role.RECEPTIONIST && actor.role() != Role.MANAGER)) {
            throw new ForbiddenException();
        }
    }

    /** Validates a positive database identifier.
     *
     * @param identifier identifier to validate
     * @param errorCode stable request error code
     */
    private void validateIdentifier(int identifier, String errorCode) {
        if (identifier < 1) {
            throw new InvalidRequestException(errorCode);
        }
    }

    /** Extracts the amount from a validated command.
     *
     * @param command payment command
     * @return requested amount
     */
    private BigDecimal commandAmount(PaymentCommand command) {
        if (command == null || command.cashRegisterShiftId() < 1) {
            throw new InvalidRequestException();
        }
        return command.amount();
    }

    /** Creates the stable simulated payment receipt from the generated database identifier.
     *
     * @param payment persisted payment
     * @param chargeReceiptNumber charge receipt, or null for a reservation payment
     * @param balanceDue current target balance
     * @return complete payment result
     */
    private PaymentResult createResult(PaymentDetails payment, String chargeReceiptNumber,
            BigDecimal balanceDue) {
        return new PaymentResult(payment, "PAY-" + payment.paymentId(), chargeReceiptNumber, balanceDue);
    }

    /** Holds one original payment and the amount that remains eligible for refund. */
    private record RefundablePayment(PaymentDetails payment, BigDecimal remainingAmount) {
    }
}