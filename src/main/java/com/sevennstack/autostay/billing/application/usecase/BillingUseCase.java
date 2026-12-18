package com.sevennstack.autostay.billing.application.usecase;

import com.sevennstack.autostay.billing.domain.dto.CashRegisterDetails;
import com.sevennstack.autostay.billing.domain.dto.ChargePreview;
import com.sevennstack.autostay.billing.domain.dto.ChargePreviewCommand;
import com.sevennstack.autostay.billing.domain.dto.ChargeDetails;
import com.sevennstack.autostay.billing.domain.dto.ChargeDraft;
import com.sevennstack.autostay.billing.domain.dto.ChargeQuery;
import com.sevennstack.autostay.billing.domain.dto.ChargeResult;
import com.sevennstack.autostay.billing.domain.dto.ChargeStayContext;
import com.sevennstack.autostay.billing.domain.dto.CreateChargeCommand;
import com.sevennstack.autostay.billing.domain.dto.MonthlyVisitDiscountConfiguration;
import com.sevennstack.autostay.billing.domain.repository.BillingRepository;
import com.sevennstack.autostay.billing.domain.repository.CashRegisterRepository;
import com.sevennstack.autostay.billing.domain.service.ReceiptNumberGenerator;
import com.sevennstack.autostay.billing.domain.service.VisitDiscountCalculator;
import com.sevennstack.autostay.pricing.domain.dto.StayPriceBreakdown;
import com.sevennstack.autostay.pricing.domain.dto.StayPricingInput;
import com.sevennstack.autostay.pricing.domain.service.StayPriceCalculator;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.service.SystemConfigurationReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates final charges and serves branch-scoped charge history. */
@Service
@Transactional(readOnly = true)
public class BillingUseCase {
    private static final int CURRENCY_SCALE = 2;
    private static final BigDecimal MAX_PERCENTAGE = BigDecimal.valueOf(100);
    private static final String GRACE_PERIOD_MINUTES_KEY = "pricing_grace_period_minutes";
    private static final String OVERTIME_INTERVAL_MINUTES_KEY = "pricing_overtime_interval_minutes";

    private final BillingRepository billingRepository;
    private final CashRegisterRepository cashRegisterRepository;
    private final StayPriceCalculator stayPriceCalculator;
    private final SystemConfigurationReader configurationReader;
    private final VisitDiscountCalculator visitDiscountCalculator;
    private final ReceiptNumberGenerator receiptNumberGenerator;
    private final Clock clock;
    private final ZoneId businessTimeZone;

    /** Creates the use case with its ports and business time zone.
     *
     * @param billingRepository billing persistence operations
     * @param cashRegisterRepository current register lookup operations
     * @param stayPriceCalculator historical stay price calculation contract
     * @param configurationReader validated global configuration access
     * @param visitDiscountCalculator monthly discount calculation contract
     * @param receiptNumberGenerator receipt identifier generation contract
     * @param clock server clock used to validate and timestamp the charge
     * @param businessTimeZone configured time zone used to determine the visit month
     */
    public BillingUseCase(BillingRepository billingRepository, CashRegisterRepository cashRegisterRepository,
            StayPriceCalculator stayPriceCalculator,
            SystemConfigurationReader configurationReader, VisitDiscountCalculator visitDiscountCalculator,
            ReceiptNumberGenerator receiptNumberGenerator, Clock clock,
            @Value("${app.business-time-zone}") String businessTimeZone) {
        this.billingRepository = billingRepository;
        this.cashRegisterRepository = cashRegisterRepository;
        this.stayPriceCalculator = stayPriceCalculator;
        this.configurationReader = configurationReader;
        this.visitDiscountCalculator = visitDiscountCalculator;
        this.receiptNumberGenerator = receiptNumberGenerator;
        this.clock = clock;
        this.businessTimeZone = ZoneId.of(businessTimeZone);
    }

    /** Lists charges visible to the authenticated receptionist or branch manager.
     *
     * @param query filters and page options
     * @param actor authenticated operational user
     * @return matching charge history
     */
    public PageResult<ChargeDetails> listCharges(AuthenticatedUser actor, ChargeQuery query) {
        requireChargeReader(actor);
        if (query == null) {
            throw new InvalidRequestException();
        }
        Integer registerId = currentRegisterId(actor);
        if (actor.role() == Role.RECEPTIONIST && registerId == null) {
            return new PageResult<>(List.of(), query.page(), query.size(), 0);
        }
        return billingRepository.findCharges(actor.branchId(), registerId, query);
    }

    /** Finds a charge visible to the authenticated receptionist or branch manager.
     *
     * @param actor authenticated operational user
     * @param chargeId charge identifier
     * @return charge receipt and payment history
     */
    public ChargeDetails getCharge(AuthenticatedUser actor, int chargeId) {
        requireChargeReader(actor);
        if (chargeId < 1) {
            throw new InvalidRequestException();
        }
        Integer registerId = currentRegisterId(actor);
        if (actor.role() == Role.RECEPTIONIST && registerId == null) {
            throw new ResourceNotFoundException("charge_not_found");
        }
        Optional<ChargeDetails> charge = billingRepository.findCharge(chargeId, actor.branchId(), registerId);
        if (charge.isEmpty()) {
            throw new ResourceNotFoundException("charge_not_found");
        }
        return charge.get();
    }

    /** Checks whether a stay already has an issued charge before new orders are accepted.
     *
     * @param actor authenticated receptionist coordinating the stay
     * @param stayId active stay identifier
     * @return whether an issued charge exists
     */
    public boolean hasIssuedChargeForStay(AuthenticatedUser actor, int stayId) {
        requireCashier(actor);
        if (stayId < 1) {
            throw new InvalidRequestException();
        }
        return billingRepository.hasIssuedCharge(stayId, actor.branchId());
    }

    /** Loads the issued charge for reuse by a later partial-payment checkout attempt.
     *
     * @param actor authenticated receptionist
     * @param stayId active stay identifier
     * @return issued charge if one exists in the actor's branch
     */
    @Transactional
    public Optional<ChargeResult> findIssuedChargeForStay(AuthenticatedUser actor, int stayId) {
        requireCashier(actor);
        if (stayId < 1) {
            throw new InvalidRequestException();
        }
        return billingRepository.findIssuedChargeForStay(stayId, actor.branchId());
    }

    /** Calculates a checkout preview without locking or persisting financial records.
     *
     * @param command trusted backend checkout and financial context
     * @param actor authenticated cashier requesting the preview
     * @return authoritative calculation using the stay's historical prices
     */
    @Transactional(readOnly = true)
    public ChargePreview previewCharge(ChargePreviewCommand command, AuthenticatedUser actor) {
        requireCashier(actor);
        validatePreviewCommand(command);
        if (command.checkOutAt().isAfter(clock.instant())) {
            throw new InvalidRequestException("checkout_time_must_not_be_in_the_future");
        }

        Optional<ChargeStayContext> stayContext = billingRepository.findStayForPreview(command.stayId());
        if (stayContext.isEmpty()) {
            throw new ResourceNotFoundException("stay_not_found");
        }
        ChargeStayContext stay = stayContext.get();
        validateStay(stay, command.checkOutAt(), actor);
        ChargeCalculation calculation = calculateCharge(stay, command.checkOutAt(),
                command.consumptionAmount(), command.appliedDeposit());
        StayPricingCalculation pricing = calculation.pricing();
        StayPriceBreakdown price = pricing.breakdown();

        return new ChargePreview(stay.stayId(), stay.roomNumber(), stay.roomTypeName(),
                stay.stayShiftCode(), stay.stayShiftName(), stay.plate(), stay.anonymousCode(),
                stay.checkInAt(), stay.scheduledEndAt(),
                command.checkOutAt(), pricing.stayedMinutes(), pricing.graceMinutes(), pricing.overtimeMinutes(),
                toDatabaseInteger(price.overtimeIntervals()), pricing.intervalMinutes(),
                price.appliedOvertimeHourlyRate(), price.appliedShiftPrice(), stay.surchargePercentage(),
                price.overtimeCharge(), calculation.visitCount(), calculation.discountPercentage(),
                calculation.discountAmount(), calculation.appliedDeposit(), calculation.consumptionAmount(),
                calculation.total());
    }

    /** Creates one final charge without completing the stay or processing payment.
     *
     * @param command trusted backend checkout and financial context
     * @param actor authenticated cashier creating the charge
     * @return persisted charge with its full breakdown
     */
    @Transactional
    public ChargeResult createCharge(CreateChargeCommand command, AuthenticatedUser actor) {
        requireCashier(actor);
        validateCommand(command);

        Instant chargedAt = clock.instant();
        if (command.checkOutAt().isAfter(chargedAt)) {
            throw new InvalidRequestException("checkout_time_must_not_be_in_the_future");
        }

        // Lock the stay before calculating so concurrent check-outs cannot issue duplicate charges.
        Optional<ChargeStayContext> stayContext = billingRepository.findStayForCharge(command.stayId());
        if (stayContext.isEmpty()) {
            throw new ResourceNotFoundException("stay_not_found");
        }
        ChargeStayContext stay = stayContext.get();
        validateStay(stay, command.checkOutAt(), actor);

        // Keep the register open and assigned to this cashier until the charge transaction completes.
        if (!billingRepository.lockOpenCashRegisterShift(
                command.cashRegisterShiftId(), actor.userId(), stay.branchId())) {
            throw new ConflictException("cash_register_shift_unavailable");
        }
        if (billingRepository.hasIssuedCharge(stay.stayId(), stay.branchId())) {
            throw new ConflictException("charge_already_issued");
        }

        ChargeCalculation calculation = calculateCharge(stay, command.checkOutAt(),
                command.consumptionAmount(), command.appliedDeposit());
        StayPriceBreakdown price = calculation.pricing().breakdown();

        // Persist only after the complete calculation and all operational checks succeed.
        int overtimeIntervals = toDatabaseInteger(price.overtimeIntervals());
        ChargeDraft draft = new ChargeDraft(receiptNumberGenerator.generate(), stay.stayId(),
                command.cashRegisterShiftId(), actor.userId(), chargedAt, price.appliedShiftPrice(),
                calculation.pricing().overtimeMinutes(), overtimeIntervals, price.overtimeCharge(),
                calculation.consumptionAmount(), calculation.discountPercentage(),
                calculation.discountAmount(), calculation.appliedDeposit(), calculation.total());
        return billingRepository.saveCharge(draft, calculation.visitCount());
    }

    /** Verifies that only a receptionist with a branch assignment can create a checkout charge.
     *
     * @param actor authenticated actor
     */
    private void requireCashier(AuthenticatedUser actor) {
        if (actor == null || actor.role() != Role.RECEPTIONIST || actor.userId() < 1
                || actor.branchId() == null || actor.branchId() < 1) {
            throw new ForbiddenException();
        }
    }

    /** Allows charge-history reads only for reception and management at an assigned branch. */
    private void requireChargeReader(AuthenticatedUser actor) {
        if (actor == null || actor.userId() < 1 || actor.branchId() == null || actor.branchId() < 1
                || (actor.role() != Role.RECEPTIONIST && actor.role() != Role.MANAGER)) {
            throw new ForbiddenException();
        }
    }

    /** Returns the actor's current open register, or no scope for branch managers. */
    private Integer currentRegisterId(AuthenticatedUser actor) {
        if (actor.role() == Role.MANAGER) {
            return null;
        }
        Optional<CashRegisterDetails> register = cashRegisterRepository.findCurrent(
                actor.branchId(), actor.userId());
        if (register.isEmpty()) {
            return null;
        }
        return register.get().id();
    }

    /** Rejects invalid command values before any database locks are acquired.
     *
     * @param command checkout data from a trusted backend caller
     */
    private void validateCommand(CreateChargeCommand command) {
        if (command == null || command.stayId() < 1 || command.cashRegisterShiftId() < 1
                || command.checkOutAt() == null || command.consumptionAmount() == null
                || command.appliedDeposit() == null || command.consumptionAmount().signum() < 0
                || command.appliedDeposit().signum() < 0) {
            throw new InvalidRequestException();
        }
    }

    /** Validates backend-owned values for a read-only charge preview. */
    private void validatePreviewCommand(ChargePreviewCommand command) {
        if (command == null || command.stayId() < 1 || command.checkOutAt() == null
                || command.consumptionAmount() == null || command.appliedDeposit() == null
                || command.consumptionAmount().signum() < 0 || command.appliedDeposit().signum() < 0) {
            throw new InvalidRequestException();
        }
    }

    /** Checks the stay status, branch, dates, and historical rate relationships.
     *
     * @param stay loaded historical context
     * @param checkOutAt server-generated check-out instant
     * @param actor authenticated cashier
     */
    private void validateStay(ChargeStayContext stay, Instant checkOutAt, AuthenticatedUser actor) {
        if (!"ACTIVE".equals(stay.status())) {
            throw new ConflictException("stay_not_active");
        }
        if (!Objects.equals(actor.branchId(), stay.branchId())) {
            throw new ForbiddenException();
        }
        if (checkOutAt.isBefore(stay.checkInAt()) || !stay.scheduledEndAt().isAfter(stay.checkInAt())) {
            throw new InvalidRequestException("invalid_stay_time_range");
        }

        // Guard against corrupted references even though foreign keys protect row existence.
        if (stay.customerId() < 1 || stay.roomTypeId() != stay.rateRoomTypeId()
                || stay.roomTypeId() != stay.overtimeRoomTypeId()
                || stay.stayShiftId() != stay.rateStayShiftId()
                || stay.shiftPrice() == null || stay.shiftPrice().signum() < 0
                || stay.overtimeHourlyRate() == null || stay.overtimeHourlyRate().signum() < 0
                || stay.surchargePercentage() == null || stay.surchargePercentage().signum() < 0
                || stay.surchargePercentage().compareTo(MAX_PERCENTAGE) > 0) {
            throw new ConflictException("stay_pricing_snapshot_invalid");
        }
    }

    /** Calculates the lodging price using the stay's saved rates and surcharge.
     *
     * @param stay historical stay context
     * @param checkOutAt server-generated check-out instant
     * @return priced shift and overtime breakdown
     */
    private StayPricingCalculation calculateStayPrice(ChargeStayContext stay, Instant checkOutAt) {
        LocalDateTime checkIn = LocalDateTime.ofInstant(stay.checkInAt(), businessTimeZone);
        LocalDateTime checkOut = LocalDateTime.ofInstant(checkOutAt, businessTimeZone);
        Duration shiftDuration = Duration.between(stay.checkInAt(), stay.scheduledEndAt());
        BigDecimal surchargeRate = stay.surchargePercentage().movePointLeft(2);
        int graceMinutes = configurationReader.requirePositiveInteger(GRACE_PERIOD_MINUTES_KEY);
        int intervalMinutes = configurationReader.requirePositiveInteger(OVERTIME_INTERVAL_MINUTES_KEY);
        Duration gracePeriod = Duration.ofMinutes(graceMinutes);
        Duration overtimeInterval = Duration.ofMinutes(intervalMinutes);
        StayPricingInput input = new StayPricingInput(checkIn, checkOut, shiftDuration, stay.shiftPrice(),
                stay.overtimeHourlyRate(), surchargeRate, gracePeriod, overtimeInterval);
        StayPriceBreakdown breakdown = stayPriceCalculator.calculate(input);
        int stayedMinutes = toDatabaseInteger(Duration.between(stay.checkInAt(), checkOutAt).toMinutes());
        int overtimeMinutes = calculateOvertimeMinutes(stay, checkOutAt);
        return new StayPricingCalculation(breakdown, stayedMinutes, graceMinutes,
                overtimeMinutes, intervalMinutes);
    }

    /** Shares authoritative pricing, visit-discount, and total calculations between preview and charge. */
    private ChargeCalculation calculateCharge(ChargeStayContext stay, Instant checkOutAt,
            BigDecimal consumptionValue, BigDecimal depositValue) {
        StayPricingCalculation pricing = calculateStayPrice(stay, checkOutAt);
        long visitCount = countVisits(stay);
        MonthlyVisitDiscountConfiguration discountConfiguration =
                billingRepository.findMonthlyVisitDiscountConfiguration();
        BigDecimal lodgingSubtotal = pricing.breakdown().totalPrice();
        var discount = visitDiscountCalculator.calculate(lodgingSubtotal, visitCount, discountConfiguration);
        BigDecimal consumptionAmount = toCurrency(consumptionValue);
        BigDecimal appliedDeposit = toCurrency(depositValue);
        BigDecimal total = toCurrency(lodgingSubtotal.subtract(discount.discountAmount())
                .add(consumptionAmount).subtract(appliedDeposit));
        if (total.signum() < 0) {
            throw new InvalidRequestException("applied_deposit_exceeds_charge");
        }
        return new ChargeCalculation(pricing, visitCount, consumptionAmount, discount.discountPercentage(),
                discount.discountAmount(), appliedDeposit, total);
    }

    /** Counts completed stays in the check-in month and adds the current stay once.
     *
     * @param stay active stay being charged
     * @return eligible visit count
     */
    private long countVisits(ChargeStayContext stay) {
        YearMonth checkInMonth = YearMonth.from(stay.checkInAt().atZone(businessTimeZone));
        Instant monthStart = checkInMonth.atDay(1).atStartOfDay(businessTimeZone).toInstant();
        Instant monthEnd = checkInMonth.plusMonths(1).atDay(1).atStartOfDay(businessTimeZone).toInstant();
        long completedVisits = billingRepository.countCompletedStays(
                stay.customerId(), monthStart, monthEnd, stay.stayId());
        return Math.addExact(completedVisits, 1);
    }

    /** Returns the elapsed overtime duration in whole minutes.
     *
     * @param stay historical stay context
     * @param checkOutAt server-generated check-out instant
     * @return whole overtime minutes, or zero when checkout is before shift end
     */
    private int calculateOvertimeMinutes(ChargeStayContext stay, Instant checkOutAt) {
        if (!checkOutAt.isAfter(stay.scheduledEndAt())) {
            return 0;
        }
        long overtimeMinutes = Duration.between(stay.scheduledEndAt(), checkOutAt).toMinutes();
        return toDatabaseInteger(overtimeMinutes);
    }

    /** Ensures a calculated quantity fits the integer columns in the charge table.
     *
     * @param value calculated non-negative quantity
     * @return value represented as an integer
     */
    private int toDatabaseInteger(long value) {
        if (value < 0 || value > Integer.MAX_VALUE) {
            throw new InvalidRequestException("charge_quantity_out_of_range");
        }
        return (int) value;
    }

    /** Normalizes a money amount to the currency precision used by the database.
     *
     * @param amount amount to round
     * @return amount rounded to two decimal places
     */
    private BigDecimal toCurrency(BigDecimal amount) {
        return amount.setScale(CURRENCY_SCALE, RoundingMode.HALF_UP);
    }

    /** Holds one shared result used by persisted charges and read-only previews. */
    private record ChargeCalculation(StayPricingCalculation pricing, long visitCount,
            BigDecimal consumptionAmount, BigDecimal discountPercentage,
            BigDecimal discountAmount, BigDecimal appliedDeposit, BigDecimal total) {
    }

    /** Holds configured timing values and the calculated historical price breakdown. */
    private record StayPricingCalculation(StayPriceBreakdown breakdown, int stayedMinutes,
            int graceMinutes, int overtimeMinutes, int intervalMinutes) {
    }
}