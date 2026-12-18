package com.sevennstack.autostay.pricing.application.usecase;

import com.sevennstack.autostay.pricing.application.model.PricingAdminConfiguration;
import com.sevennstack.autostay.pricing.application.model.RoomTypePricingConfiguration;
import com.sevennstack.autostay.pricing.domain.dto.PricingChanges;
import com.sevennstack.autostay.pricing.domain.dto.PricingOvertimeRate;
import com.sevennstack.autostay.pricing.domain.dto.PricingRate;
import com.sevennstack.autostay.pricing.domain.dto.PricingStayShift;
import com.sevennstack.autostay.pricing.domain.dto.RateCatalogEntry;
import com.sevennstack.autostay.pricing.domain.dto.RateCatalogQuery;
import com.sevennstack.autostay.pricing.domain.dto.StayPriceBreakdown;
import com.sevennstack.autostay.pricing.domain.dto.StayCheckInConfiguration;
import com.sevennstack.autostay.pricing.domain.dto.StayPricingConfiguration;
import com.sevennstack.autostay.pricing.domain.dto.StayPricingInput;
import com.sevennstack.autostay.pricing.domain.repository.PricingRepository;
import com.sevennstack.autostay.pricing.domain.repository.RateCatalogRepository;
import com.sevennstack.autostay.pricing.domain.service.StayPriceCalculator;
import com.sevennstack.autostay.rooms.domain.repository.RoomTypeRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.service.SystemConfigurationReader;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates pricing quotes and administrative configuration changes. */
@Service
@Transactional(readOnly = true)
public class PricingUseCase {
    private static final BigDecimal MAX_PERCENTAGE = BigDecimal.valueOf(100);
    private static final String GRACE_PERIOD_MINUTES_KEY = "pricing_grace_period_minutes";
    private static final String OVERTIME_INTERVAL_MINUTES_KEY = "pricing_overtime_interval_minutes";

    private final PricingRepository pricingRepository;
    private final RoomTypeRepository roomTypeRepository;
    private final StayPriceCalculator calculator;
    private final Clock clock;
    private final RateCatalogRepository rateCatalogRepository;
    private final SystemConfigurationReader configurationReader;

    /** Creates the pricing use case with its required ports and clock.
     *
     * @param pricingRepository pricing configuration persistence
     * @param roomTypeRepository room type catalog access
     * @param calculator stay price calculation contract
     * @param clock source of the current date
     * @param rateCatalogRepository paginated rate catalog access
     * @param configurationReader validated global configuration access
     */
    public PricingUseCase(PricingRepository pricingRepository, RoomTypeRepository roomTypeRepository,
            StayPriceCalculator calculator, Clock clock, RateCatalogRepository rateCatalogRepository,
            SystemConfigurationReader configurationReader) {
        this.pricingRepository = pricingRepository;
        this.roomTypeRepository = roomTypeRepository;
        this.calculator = calculator;
        this.clock = clock;
        this.rateCatalogRepository = rateCatalogRepository;
        this.configurationReader = configurationReader;
    }

    /** Quotes the price for a stay using the configuration effective at check-in.
     *
     * @param actor authenticated user requesting the quote
     * @param roomTypeId selected room type
     * @param stayShiftId selected stay shift
     * @param checkIn local check-in date and time
     * @param checkOut local check-out date and time
     * @return calculated price breakdown
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public StayPriceBreakdown quote(AuthenticatedUser actor, int roomTypeId, int stayShiftId,
            LocalDateTime checkIn, LocalDateTime checkOut) {
        requirePricingReader(actor);

        // Validate identifiers and the requested time range before reading configuration.
        if (roomTypeId <= 0 || stayShiftId <= 0) {
            throw new InvalidRequestException();
        }
        if (checkIn == null || checkOut == null) {
            throw new InvalidRequestException();
        }
        if (checkOut.isBefore(checkIn)) {
            throw new InvalidRequestException();
        }
        if (roomTypeRepository.findById(roomTypeId).isEmpty()) {
            throw new ResourceNotFoundException("room_type_not_found");
        }

        // Select rates and surcharge using the check-in date and weekday.
        LocalDate pricingDate = checkIn.toLocalDate();
        int isoDay = checkIn.getDayOfWeek().getValue();
        var configurationResult = pricingRepository.findConfiguration(
                roomTypeId, stayShiftId, pricingDate, isoDay);
        if (configurationResult.isEmpty()) {
            throw new ResourceNotFoundException("pricing_configuration_not_found");
        }
        StayPricingConfiguration configuration = configurationResult.get();
        BigDecimal surchargeRate = configuration.surchargePercentage().movePointLeft(2);
        Duration gracePeriod = Duration.ofMinutes(
                configurationReader.requirePositiveInteger(GRACE_PERIOD_MINUTES_KEY));
        Duration overtimeInterval = Duration.ofMinutes(
                configurationReader.requirePositiveInteger(OVERTIME_INTERVAL_MINUTES_KEY));

        // Pass resolved values to the pricing contract for calculation.
        StayPricingInput input = new StayPricingInput(checkIn, checkOut, resolveDuration(configuration, checkIn),
                configuration.shiftPrice(), configuration.overtimeHourlyRate(), surchargeRate,
                gracePeriod, overtimeInterval);
        return calculator.calculate(input);
    }

    /** Resolves the historical pricing references required to register a stay.
     *
     * @param actor authenticated receptionist or other authorized pricing reader
     * @param roomTypeId room type selected by the room catalog
     * @param stayShiftId purchased stay shift
     * @param checkIn local business date and time generated by the backend
     * @return effective rate references, surcharge, and scheduled end time
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public StayCheckInConfiguration resolveCheckInConfiguration(
            AuthenticatedUser actor, int roomTypeId, int stayShiftId, LocalDateTime checkIn) {
        requirePricingReader(actor);
        if (roomTypeId <= 0 || stayShiftId <= 0 || checkIn == null) {
            throw new InvalidRequestException();
        }
        if (roomTypeRepository.findById(roomTypeId).isEmpty()) {
            throw new ResourceNotFoundException("room_type_not_found");
        }

        // Resolve effective rates using the local check-in date and weekday.
        int isoDay = checkIn.getDayOfWeek().getValue();
        var configurationResult = pricingRepository.findConfiguration(
                roomTypeId, stayShiftId, checkIn.toLocalDate(), isoDay);
        if (configurationResult.isEmpty()) {
            throw new ResourceNotFoundException("pricing_configuration_not_found");
        }
        StayPricingConfiguration configuration = configurationResult.get();
        Duration shiftDuration = resolveDuration(configuration, checkIn);
        return new StayCheckInConfiguration(configuration.rateId(), configuration.overtimeRateId(),
                configuration.surchargePercentage(), checkIn.plus(shiftDuration));
    }

    /** Returns the configured stay shifts to authorized operational roles.
     *
     * @param actor authenticated user requesting the catalog
     * @return configured stay shifts
     */
    @Transactional(readOnly = true)
    public List<PricingStayShift> getStayShifts(AuthenticatedUser actor) {
        requirePricingReader(actor);
        return pricingRepository.findShifts();
    }

    /** Returns current pricing configuration for an administrator.
     *
     * @param actor authenticated user requesting the configuration
     * @return room types, shifts, rates, and surcharge percentages
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PricingAdminConfiguration getRates(AuthenticatedUser actor) {
        requireAdministrator(actor);
        LocalDate today = LocalDate.now(clock);

        // Gather each part of the current catalog into one response model.
        var roomTypes = roomTypeRepository.findCatalog();
        var shifts = pricingRepository.findShifts();
        var rates = pricingRepository.findRates(today);
        var overtimeRates = pricingRepository.findOvertimeRates(today);
        var surchargeDays = pricingRepository.findSurchargeDays();
        return new PricingAdminConfiguration(roomTypes, shifts, rates, overtimeRates, surchargeDays);
    }

    /** Validates and saves a complete administrative pricing update.
     *
     * @param actor authenticated user submitting the update
     * @param changes new rates and surcharge percentages
     * @return saved configuration effective today
     */
    @Transactional
    public PricingAdminConfiguration saveRates(AuthenticatedUser actor, PricingChanges changes) {
        requireAdministrator(actor);
        validateChanges(changes);

        // Persist new values with today's effective date, then return the refreshed view.
        pricingRepository.save(changes, LocalDate.now(clock));
        return getRates(actor);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<RateCatalogEntry> findAll(AuthenticatedUser actor, RateCatalogQuery query) {
        requireAdministrator(actor);
        LocalDate date = query.asOfDate() == null ? LocalDate.now(clock) : query.asOfDate();
        return rateCatalogRepository.search(new RateCatalogQuery(query.roomTypeId(), query.stayShiftId(),
                query.kind(), date, query.page(), query.size(), query.sort(), query.direction()));
    }

    /** Returns active rates for one room type.
     *
     * @param actor authenticated administrator
     * @param roomTypeId selected room type
     * @return configured shifts, base rates, and overtime rate
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public RoomTypePricingConfiguration getRoomTypeRates(AuthenticatedUser actor, int roomTypeId) {
        requireAdministrator(actor);
        var roomTypeResult = roomTypeRepository.findById(roomTypeId);
        if (roomTypeResult.isEmpty()) {
            throw new ResourceNotFoundException("room_type_not_found");
        }
        var roomType = roomTypeResult.get();
        LocalDate today = LocalDate.now(clock);
        List<PricingRate> rates = new ArrayList<>();
        for (PricingRate rate : pricingRepository.findRates(today)) {
            if (rate.roomTypeId() == roomTypeId) {
                rates.add(rate);
            }
        }
        PricingOvertimeRate overtime = null;
        for (PricingOvertimeRate rate : pricingRepository.findOvertimeRates(today)) {
            if (rate.roomTypeId() == roomTypeId) {
                overtime = rate;
                break;
            }
        }
        return new RoomTypePricingConfiguration(roomType, pricingRepository.findShifts(), rates, overtime);
    }

    @Transactional
    public RoomTypePricingConfiguration saveRoomTypeRates(AuthenticatedUser actor, int roomTypeId,
            PricingChanges changes) {
        requireAdministrator(actor);
        if (roomTypeRepository.findById(roomTypeId).isEmpty()) {
            throw new ResourceNotFoundException("room_type_not_found");
        }
        if (changes == null || changes.rates() == null || changes.overtime() == null
                || changes.surchargeDays() == null || !changes.surchargeDays().isEmpty()) {
            throw new InvalidRequestException();
        }
        Set<Integer> shiftIds = new HashSet<>();
        for (var shift : pricingRepository.findShifts()) shiftIds.add(shift.id());
        if (shiftIds.isEmpty()) throw new InvalidRequestException();
        validateRates(changes.rates(), Set.of(roomTypeId), shiftIds);
        validateOvertimeRates(changes.overtime(), Set.of(roomTypeId));
        pricingRepository.save(changes, LocalDate.now(clock));
        return getRoomTypeRates(actor, roomTypeId);
    }

    private Duration resolveDuration(StayPricingConfiguration configuration, LocalDateTime checkIn) {
        if (configuration.startTime() == null) return configuration.shiftDuration();
        var start = configuration.startTime();
        var end = configuration.endTime();
        var time = checkIn.toLocalTime();
        boolean overnight = start.isAfter(end);
        boolean withinWindow = overnight ? !time.isBefore(start) || time.isBefore(end)
                : !time.isBefore(start) && time.isBefore(end);
        if (!withinWindow) throw new InvalidRequestException("outside_stay_shift_schedule");
        LocalDate endDate = checkIn.toLocalDate();
        if (overnight && !time.isBefore(start)) endDate = endDate.plusDays(1);
        return Duration.between(checkIn, LocalDateTime.of(endDate, end));
    }

    /** Checks that an update contains a complete and valid pricing catalog.
     *
     * @param changes submitted configuration
     */
    private void validateChanges(PricingChanges changes) {
        if (changes == null) {
            throw new InvalidRequestException();
        }
        if (changes.rates() == null || changes.overtime() == null || changes.surchargeDays() == null) {
            throw new InvalidRequestException();
        }
        if (changes.rates().isEmpty() || changes.overtime().isEmpty() || changes.surchargeDays().size() != 7) {
            throw new InvalidRequestException();
        }

        // Load valid identifiers to reject references outside the current catalogs.
        Set<Integer> roomTypeIds = new HashSet<>();
        for (var roomType : roomTypeRepository.findCatalog()) {
            roomTypeIds.add(roomType.id());
        }

        Set<Integer> shiftIds = new HashSet<>();
        for (var shift : pricingRepository.findShifts()) {
            shiftIds.add(shift.id());
        }

        if (roomTypeIds.isEmpty() || shiftIds.isEmpty()) {
            throw new InvalidRequestException();
        }

        validateRates(changes.rates(), roomTypeIds, shiftIds);
        validateOvertimeRates(changes.overtime(), roomTypeIds);
        validateSurcharges(changes.surchargeDays());
    }

    /** Validates base rates and requires one entry per room type and shift.
     *
     * @param rates submitted base rates
     * @param roomTypeIds known room type identifiers
     * @param shiftIds known stay shift identifiers
     */
    private void validateRates(List<PricingChanges.RateChange> rates, Set<Integer> roomTypeIds,
            Set<Integer> shiftIds) {
        Set<String> rateKeys = new HashSet<>();
        for (PricingChanges.RateChange rate : rates) {
            if (rate == null) {
                throw new InvalidRequestException();
            }
            if (!roomTypeIds.contains(rate.roomTypeId()) || !shiftIds.contains(rate.stayShiftId())) {
                throw new InvalidRequestException();
            }
            if (!validAmount(rate.amount())) {
                throw new InvalidRequestException();
            }

            // Track each room-type/shift pair to reject duplicates.
            String rateKey = rate.roomTypeId() + ":" + rate.stayShiftId();
            if (!rateKeys.add(rateKey)) {
                throw new InvalidRequestException();
            }
        }

        // Ensure every room type has a rate for every configured shift.
        int expectedRateCount = roomTypeIds.size() * shiftIds.size();
        if (rateKeys.size() != expectedRateCount) {
            throw new InvalidRequestException();
        }
    }

    /** Validates one overtime rate for every room type.
     *
     * @param rates submitted overtime rates
     * @param roomTypeIds known room type identifiers
     */
    private void validateOvertimeRates(List<PricingChanges.OvertimeRateChange> rates, Set<Integer> roomTypeIds) {
        Set<Integer> overtimeRoomTypes = new HashSet<>();
        for (PricingChanges.OvertimeRateChange rate : rates) {
            if (rate == null) {
                throw new InvalidRequestException();
            }
            if (!roomTypeIds.contains(rate.roomTypeId())) {
                throw new InvalidRequestException();
            }
            if (!validAmount(rate.hourlyAmount())) {
                throw new InvalidRequestException();
            }
            if (!overtimeRoomTypes.add(rate.roomTypeId())) {
                throw new InvalidRequestException();
            }
        }

        // Require exactly one overtime rate for each room type.
        if (!overtimeRoomTypes.equals(roomTypeIds)) {
            throw new InvalidRequestException();
        }
    }

    /** Validates a unique surcharge percentage for every ISO weekday.
     *
     * @param changes submitted weekday surcharges
     */
    private void validateSurcharges(List<PricingChanges.SurchargeChange> changes) {
        Set<Integer> surchargeDays = new HashSet<>();
        for (PricingChanges.SurchargeChange surcharge : changes) {
            if (surcharge == null) {
                throw new InvalidRequestException();
            }
            if (surcharge.isoDay() < 1 || surcharge.isoDay() > 7) {
                throw new InvalidRequestException();
            }
            if (surcharge.percentage() == null || surcharge.percentage().scale() > 2 || surcharge.percentage().signum() < 0
                    || surcharge.percentage().compareTo(MAX_PERCENTAGE) > 0) {
                throw new InvalidRequestException();
            }
            if (!surchargeDays.add(surcharge.isoDay())) {
                throw new InvalidRequestException();
            }
        }

        // Require a surcharge entry for all seven weekdays.
        if (surchargeDays.size() != 7) {
            throw new InvalidRequestException();
        }
    }

    /** Restricts administrative configuration access to administrators.
     *
     * @param actor authenticated user to check
     */
    private void requireAdministrator(AuthenticatedUser actor) {
        if (actor == null) {
            throw new ForbiddenException();
        }
        if (actor.role() != Role.ADMINISTRATOR) {
            throw new ForbiddenException();
        }
    }

    private boolean validAmount(BigDecimal amount) {
        return amount != null && amount.signum() > 0 && amount.scale() <= 2
                && amount.compareTo(new BigDecimal("99999999.99")) <= 0;
    }

    /** Allows authorized roles to request pricing quotes.
     *
     * @param actor authenticated user to check
     */
    private void requirePricingReader(AuthenticatedUser actor) {
        if (actor == null) {
            throw new ForbiddenException();
        }

        Role role = actor.role();
        boolean canReadPricing = role == Role.ADMINISTRATOR || role == Role.MANAGER || role == Role.RECEPTIONIST;
        if (!canReadPricing) {
            throw new ForbiddenException();
        }
    }
}
