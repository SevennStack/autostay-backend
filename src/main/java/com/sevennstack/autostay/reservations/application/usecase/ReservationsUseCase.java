package com.sevennstack.autostay.reservations.application.usecase;

import com.sevennstack.autostay.billing.application.usecase.PaymentUseCase;
import com.sevennstack.autostay.billing.domain.dto.PaymentCommand;
import com.sevennstack.autostay.billing.domain.dto.PaymentRefundCommand;
import com.sevennstack.autostay.billing.domain.dto.PaymentRefundResult;
import com.sevennstack.autostay.billing.domain.dto.PaymentResult;
import com.sevennstack.autostay.pricing.application.usecase.PricingUseCase;
import com.sevennstack.autostay.pricing.domain.dto.StayCheckInConfiguration;
import com.sevennstack.autostay.pricing.domain.dto.StayPriceBreakdown;
import com.sevennstack.autostay.reservations.application.model.ReservationCreationResult;
import com.sevennstack.autostay.reservations.application.model.ReservationCancellationResult;
import com.sevennstack.autostay.reservations.application.model.ReservationArrivalResult;
import com.sevennstack.autostay.reservations.application.model.ReservationQuoteResult;
import com.sevennstack.autostay.reservations.application.service.ReservationConfigurationService;
import com.sevennstack.autostay.reservations.domain.dto.ReservationCommand;
import com.sevennstack.autostay.reservations.domain.dto.ReservationCancellationCommand;
import com.sevennstack.autostay.reservations.domain.dto.ReservationDetails;
import com.sevennstack.autostay.reservations.domain.dto.ReservationQuoteCommand;
import com.sevennstack.autostay.reservations.domain.dto.ReservationQuery;
import com.sevennstack.autostay.reservations.domain.enums.ReservationStatus;
import com.sevennstack.autostay.reservations.domain.repository.ReservationRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.service.AuditUserContext;
import com.sevennstack.autostay.rooms.application.model.RoomResult;
import com.sevennstack.autostay.rooms.application.usecase.RoomsUseCase;
import com.sevennstack.autostay.stays.domain.dto.CustomerIdentity;
import com.sevennstack.autostay.stays.domain.dto.CustomerIdentityCommand;
import com.sevennstack.autostay.stays.domain.dto.CheckInReservationCommand;
import com.sevennstack.autostay.stays.application.usecase.StaysUseCase;
import com.sevennstack.autostay.stays.application.model.StayCheckInResult;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates reservation lifecycle, server-side pricing, deposit collection, and branch-scoped reads. */
@Service
@Transactional(readOnly = true)
public class ReservationsUseCase {
    private static final int CURRENCY_SCALE = 2;
    private static final BigDecimal PERCENTAGE_DIVISOR = BigDecimal.valueOf(100);
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999.99");
    private static final int NO_SHOW_BATCH_SIZE = 100;

    private final ReservationRepository reservationRepository;
    private final RoomsUseCase roomsUseCase;
    private final StaysUseCase staysUseCase;
    private final PricingUseCase pricingUseCase;
    private final PaymentUseCase paymentUseCase;
    private final ReservationConfigurationService configurationService;
    private final AuditUserContext auditUserContext;
    private final Clock clock;
    private final ZoneId businessTimeZone;

    /** Creates the reservation use case with typed contracts to neighboring modules.
     *
     * @param reservationRepository reservation persistence
     * @param roomsUseCase room reservation transitions
     * @param staysUseCase customer identity resolution
     * @param pricingUseCase server-side pricing
     * @param paymentUseCase deposit payment recording
     * @param configurationService reservation rules
     * @param auditUserContext transaction-local audit actor context
     * @param clock server clock
     * @param businessTimeZone configured business time zone
     */
    public ReservationsUseCase(ReservationRepository reservationRepository, RoomsUseCase roomsUseCase,
            StaysUseCase staysUseCase, PricingUseCase pricingUseCase, PaymentUseCase paymentUseCase,
            ReservationConfigurationService configurationService, AuditUserContext auditUserContext,
            Clock clock, @Value("${app.business-time-zone}") String businessTimeZone) {
        this.reservationRepository = reservationRepository;
        this.roomsUseCase = roomsUseCase;
        this.staysUseCase = staysUseCase;
        this.pricingUseCase = pricingUseCase;
        this.paymentUseCase = paymentUseCase;
        this.configurationService = configurationService;
        this.auditUserContext = auditUserContext;
        this.clock = clock;
        this.businessTimeZone = ZoneId.of(businessTimeZone);
    }

    /** Calculates a reservation estimate without reserving the room or recording customer or payment data.
     *
     * @param actor authenticated receptionist
     * @param command selected room, stay schedule, and arrival time
     * @return estimated stay price, deposit, and no-show deadline
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReservationQuoteResult quote(AuthenticatedUser actor, ReservationQuoteCommand command) {
        requireReceptionist(actor);
        validateQuoteCommand(command);
        if (!command.expectedArrivalAt().isAfter(clock.instant())) {
            throw new InvalidRequestException("expected_arrival_must_be_future");
        }

        RoomResult room = roomsUseCase.getAvailableForReservationQuote(actor, command.roomId());
        BigDecimal estimatedAmount = calculateEstimatedAmount(actor, room.roomTypeId(),
                command.stayShiftId(), command.expectedArrivalAt());
        var reservationConfiguration = configurationService.getCurrentConfiguration();
        BigDecimal depositPercentage = reservationConfiguration.depositPercentage();
        BigDecimal depositAmount = calculateDeposit(estimatedAmount, depositPercentage);
        Instant expiresAt = command.expectedArrivalAt().plus(reservationConfiguration.noShowGracePeriod());
        return new ReservationQuoteResult(estimatedAmount, depositPercentage, depositAmount, expiresAt);
    }

    /** Creates a pending reservation and collects its configured deposit atomically.
     *
     * @param actor authenticated receptionist
     * @param command requested room, arrival, customer, and payment method
     * @return persisted reservation and deposit payment
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ReservationCreationResult create(AuthenticatedUser actor, ReservationCommand command) {
        requireReceptionist(actor);
        validateCommand(command);
        Instant now = clock.instant();
        if (!command.expectedArrivalAt().isAfter(now)) {
            throw new InvalidRequestException("expected_arrival_must_be_future");
        }

        // Establish the audit actor before room, customer, reservation, and payment writes.
        auditUserContext.setCurrentUser(actor.userId());
        RoomResult room = roomsUseCase.reserveForReservation(actor, command.roomId());
        BigDecimal estimatedAmount = calculateEstimatedAmount(actor, room.roomTypeId(),
                command.stayShiftId(), command.expectedArrivalAt());
        var reservationConfiguration = configurationService.getCurrentConfiguration();
        BigDecimal depositPercentage = reservationConfiguration.depositPercentage();
        BigDecimal depositAmount = calculateDeposit(estimatedAmount, depositPercentage);
        CustomerIdentity customer = staysUseCase.resolveReservationCustomer(actor,
                new CustomerIdentityCommand(command.licensePlate(), command.anonymousCode()));

        int reservationId = reservationRepository.create(command, customer.id(), actor.userId(),
                estimatedAmount, depositPercentage, depositAmount, now);
        ReservationDetails reservation = find(reservationId, reservationConfiguration.noShowGracePeriod());

        // Charge the exact backend-calculated deposit; a payment failure rolls back the reservation and room lock.
        PaymentResult depositPayment = null;
        if (depositAmount.signum() > 0) {
            PaymentCommand paymentCommand = new PaymentCommand(depositAmount, command.paymentMethodCode(),
                    command.cashRegisterShiftId());
            depositPayment = paymentUseCase.recordReservationPayment(actor, reservationId, paymentCommand);
            if (depositPayment.balanceDue().signum() != 0) {
                throw new ConflictException("reservation_deposit_not_paid");
            }
        }
        return new ReservationCreationResult(reservation, depositPayment);
    }

    /** Cancels a pending reservation, retaining its deposit unless a refund is requested.
     *
     * @param actor authenticated receptionist
     * @param id reservation identifier
     * @param command explicit refund choice and optional refund details
     * @return cancelled reservation and any recorded refund movements
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ReservationCancellationResult cancel(AuthenticatedUser actor, int id,
            ReservationCancellationCommand command) {
        requireReceptionist(actor);
        if (id <= 0 || command == null) {
            throw new InvalidRequestException();
        }
        auditUserContext.setCurrentUser(actor.userId());

        // Lock the reservation first so cancellation cannot race arrival or another refund request.
        var reservationResult = reservationRepository.findByIdForUpdate(id);
        if (reservationResult.isEmpty()) {
            throw new ResourceNotFoundException("reservation_not_found");
        }
        ReservationDetails reservation = reservationResult.get();
        if (reservation.branchId() != requireBranch(actor)) {
            throw new ResourceNotFoundException("reservation_not_found");
        }
        if (reservation.status() != ReservationStatus.PENDING) {
            throw new ConflictException("reservation_not_cancellable");
        }

        // Validate that refund-only values are supplied exactly when the receptionist requests a refund.
        PaymentRefundResult refund = null;
        boolean depositRetained;
        if (command.refundDeposit()) {
            if (command.paymentMethodCode() == null || command.cashRegisterShiftId() == null
                    || command.cashRegisterShiftId() <= 0) {
                throw new InvalidRequestException();
            }
            PaymentRefundCommand refundCommand = new PaymentRefundCommand(command.refundAmount(),
                    command.paymentMethodCode(), command.cashRegisterShiftId());
            refund = paymentUseCase.refundReservationDeposit(actor, id, refundCommand);
            depositRetained = refund.refundableBalanceRemaining().signum() > 0;
        } else {
            if (command.refundAmount() != null || command.paymentMethodCode() != null
                    || command.cashRegisterShiftId() != null) {
                throw new InvalidRequestException();
            }
            depositRetained = paymentUseCase.getRefundableReservationDeposit(actor, id).signum() > 0;
        }

        // Release the reserved room and update the lifecycle in the same transaction as any refund.
        roomsUseCase.releaseForReservation(actor, reservation.roomId());
        if (!reservationRepository.cancel(id, depositRetained, clock.instant())) {
            throw new ConflictException("reservation_not_cancellable");
        }
        return new ReservationCancellationResult(find(id), refund);
    }

    /** Fulfills a pending reservation by creating its linked active stay.
     *
     * @param actor authenticated receptionist
     * @param id reservation identifier
     * @return fulfilled reservation and linked stay
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ReservationArrivalResult checkIn(AuthenticatedUser actor, int id) {
        requireReceptionist(actor);
        if (id <= 0) {
            throw new InvalidRequestException();
        }
        auditUserContext.setCurrentUser(actor.userId());

        // Lock the reservation before checking its deadline so arrival and no-show serialize on one row.
        var reservationResult = reservationRepository.findByIdForUpdate(id);
        if (reservationResult.isEmpty()) {
            throw new ResourceNotFoundException("reservation_not_found");
        }
        ReservationDetails reservation = reservationResult.get();
        if (reservation.branchId() != requireBranch(actor)) {
            throw new ResourceNotFoundException("reservation_not_found");
        }
        if (reservation.status() != ReservationStatus.PENDING) {
            throw new ConflictException("reservation_not_arrivable");
        }

        Instant checkInAt = clock.instant();
        Instant expiresAt = reservation.expectedArrivalAt().plus(configurationService.getNoShowGracePeriod());
        if (!checkInAt.isBefore(expiresAt)) {
            throw new ConflictException("reservation_arrival_expired");
        }

        // A pending reservation must still have its full deposit after any payment voids.
        paymentUseCase.requireReservationDepositPaid(actor, id);
        CheckInReservationCommand command = new CheckInReservationCommand(id, reservation.roomId(),
                reservation.customerId(), reservation.stayShiftId(), checkInAt);
        StayCheckInResult stay = staysUseCase.checkInReservation(actor, command);
        if (!reservationRepository.fulfill(id, stay.checkInAt())) {
            throw new ConflictException("reservation_not_arrivable");
        }
        return new ReservationArrivalResult(find(id), stay);
    }

    /** Finds pending reservations whose configured arrival grace period has expired.
     *
     * @return bounded batch of candidate reservation identifiers
     */
    @Transactional(readOnly = true)
    public List<Integer> findNoShowCandidates() {
        Duration gracePeriod = configurationService.getNoShowGracePeriod();
        Instant expectedArrivalCutoff = clock.instant().minus(gracePeriod);
        return reservationRepository.findExpiredPendingIds(expectedArrivalCutoff, NO_SHOW_BATCH_SIZE);
    }

    /** Marks one expired pending reservation as a no-show and releases its room.
     *
     * @param id reservation identifier
     * @return true when this call processed the no-show
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public boolean processNoShow(int id) {
        if (id <= 0) {
            throw new InvalidRequestException();
        }

        // Lock and recheck the reservation because it may have arrived or been cancelled after batch selection.
        var reservationResult = reservationRepository.findByIdForUpdate(id);
        if (reservationResult.isEmpty()) {
            return false;
        }
        ReservationDetails reservation = reservationResult.get();
        if (reservation.status() != ReservationStatus.PENDING) {
            return false;
        }
        Instant now = clock.instant();
        Instant expiresAt = reservation.expectedArrivalAt()
                .plus(configurationService.getNoShowGracePeriod());
        if (now.isBefore(expiresAt)) {
            return false;
        }

        // Keep system-generated audit rows unattributed and retain only money actually collected.
        auditUserContext.clearCurrentUser();
        boolean depositRetained = paymentUseCase.getCollectedReservationDepositForNoShow(id).signum() > 0;
        roomsUseCase.releaseForNoShow(reservation.roomId());
        if (!reservationRepository.markNoShow(id, depositRetained, now)) {
            throw new ConflictException("reservation_no_show_failed");
        }
        return true;
    }

    /** Lists reservations in the authenticated actor's branch.
     *
     * @param actor authenticated receptionist or branch manager
     * @param query requested status and pagination
     * @return branch-scoped reservation page
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<ReservationDetails> list(AuthenticatedUser actor, ReservationQuery query) {
        requireReader(actor);
        if (query == null) {
            throw new InvalidRequestException();
        }
        PageResult<ReservationDetails> page = reservationRepository.findByBranch(requireBranch(actor), query);
        var noShowGracePeriod = configurationService.getNoShowGracePeriod();
        List<ReservationDetails> reservations = new ArrayList<>(page.content().size());
        for (ReservationDetails reservation : page.content()) {
            reservations.add(withExpiration(reservation, noShowGracePeriod));
        }
        return new PageResult<>(reservations, page.page(), page.size(), page.totalElements());
    }

    /** Returns one reservation only when it belongs to the actor's branch.
     *
     * @param actor authenticated receptionist or branch manager
     * @param id reservation identifier
     * @return branch-scoped reservation details
     */
    @Transactional(readOnly = true)
    public ReservationDetails get(AuthenticatedUser actor, int id) {
        requireReader(actor);
        if (id <= 0) {
            throw new InvalidRequestException();
        }
        ReservationDetails reservation = find(id);
        if (reservation.branchId() != requireBranch(actor)) {
            throw new ResourceNotFoundException("reservation_not_found");
        }
        return reservation;
    }

    /** Validates client-selected reservation fields before any room or customer changes. */
    private void validateCommand(ReservationCommand command) {
        if (command == null || command.roomId() <= 0 || command.stayShiftId() <= 0
                || command.expectedArrivalAt() == null || command.cashRegisterShiftId() <= 0
                || command.paymentMethodCode() == null || command.paymentMethodCode().isBlank()
                || command.paymentMethodCode().length() > 15) {
            throw new InvalidRequestException();
        }
    }

    /** Validates the room, schedule, and arrival values for a quote.
     *
     * @param command quote input to validate
     */
    private void validateQuoteCommand(ReservationQuoteCommand command) {
        if (command == null || command.roomId() <= 0 || command.stayShiftId() <= 0
                || command.expectedArrivalAt() == null) {
            throw new InvalidRequestException();
        }
    }

    /** Uses the authoritative pricing module to calculate a stay estimate.
     *
     * @param actor authenticated reservation operator
     * @param roomTypeId selected room type
     * @param stayShiftId selected stay schedule
     * @param expectedArrivalAt planned arrival timestamp
     * @return normalized estimated stay amount
     */
    private BigDecimal calculateEstimatedAmount(AuthenticatedUser actor, int roomTypeId,
            int stayShiftId, Instant expectedArrivalAt) {
        LocalDateTime localArrival = LocalDateTime.ofInstant(expectedArrivalAt, businessTimeZone);
        StayCheckInConfiguration stayConfiguration = pricingUseCase.resolveCheckInConfiguration(
                actor, roomTypeId, stayShiftId, localArrival);
        StayPriceBreakdown quote = pricingUseCase.quote(actor, roomTypeId, stayShiftId,
                localArrival, stayConfiguration.scheduledEndAt());
        return normalizeEstimatedAmount(quote.totalPrice());
    }

    /** Ensures estimated amount fits the database currency column. */
    private BigDecimal normalizeEstimatedAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new InvalidRequestException("reservation_estimate_invalid");
        }
        BigDecimal normalized = amount.setScale(CURRENCY_SCALE, RoundingMode.HALF_UP);
        if (normalized.compareTo(MAX_AMOUNT) > 0) {
            throw new InvalidRequestException("reservation_estimate_invalid");
        }
        return normalized;
    }

    /** Calculates a currency-rounded deposit from the current configured percentage. */
    private BigDecimal calculateDeposit(BigDecimal estimatedAmount, BigDecimal percentage) {
        return estimatedAmount.multiply(percentage).divide(PERCENTAGE_DIVISOR, CURRENCY_SCALE,
                RoundingMode.HALF_UP);
    }

    /** Loads persisted reservation details or reports a missing reservation. */
    private ReservationDetails find(int id) {
        return find(id, configurationService.getNoShowGracePeriod());
    }

    /** Loads persisted details and adds the configured no-show deadline.
     *
     * @param id reservation identifier
     * @param noShowGracePeriod configured grace period
     * @return reservation details including its deadline
     */
    private ReservationDetails find(int id, Duration noShowGracePeriod) {
        var reservation = reservationRepository.findById(id);
        if (reservation.isEmpty()) {
            throw new ResourceNotFoundException("reservation_not_found");
        }
        return withExpiration(reservation.get(), noShowGracePeriod);
    }

    /** Adds the current configured no-show grace period to a reservation arrival.
     *
     * @param reservation reservation details to enrich
     * @param noShowGracePeriod configured grace period
     * @return reservation details including its deadline
     */
    private ReservationDetails withExpiration(ReservationDetails reservation, Duration noShowGracePeriod) {
        Instant expiresAt = reservation.expectedArrivalAt().plus(noShowGracePeriod);
        return reservation.withExpiresAt(expiresAt);
    }

    /** Resolves the actor's assigned branch for reservation reads. */
    private int requireBranch(AuthenticatedUser actor) {
        if (actor.branchId() == null || actor.branchId() <= 0) {
            throw new ForbiddenException();
        }
        return actor.branchId();
    }

    /** Restricts reservation creation to reception staff. */
    private void requireReceptionist(AuthenticatedUser actor) {
        if (actor == null || actor.role() != Role.RECEPTIONIST) {
            throw new ForbiddenException();
        }
        requireBranch(actor);
    }

    /** Allows reception and management to read reservations in their assigned branch. */
    private void requireReader(AuthenticatedUser actor) {
        if (actor == null || (actor.role() != Role.RECEPTIONIST && actor.role() != Role.MANAGER)) {
            throw new ForbiddenException();
        }
        requireBranch(actor);
    }
}