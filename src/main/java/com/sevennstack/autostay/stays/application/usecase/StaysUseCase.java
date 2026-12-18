package com.sevennstack.autostay.stays.application.usecase;

import com.sevennstack.autostay.pricing.application.usecase.PricingUseCase;
import com.sevennstack.autostay.pricing.domain.dto.StayCheckInConfiguration;
import com.sevennstack.autostay.rooms.application.model.RoomResult;
import com.sevennstack.autostay.rooms.application.usecase.RoomsUseCase;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.service.AuditUserContext;
import com.sevennstack.autostay.stays.application.model.StayCheckInResult;
import com.sevennstack.autostay.stays.domain.dto.CheckInCommand;
import com.sevennstack.autostay.stays.domain.dto.CheckInReservationCommand;
import com.sevennstack.autostay.stays.domain.dto.CustomerIdentityCommand;
import com.sevennstack.autostay.stays.domain.dto.CustomerIdentity;
import com.sevennstack.autostay.stays.domain.enums.StayStatus;
import com.sevennstack.autostay.stays.domain.repository.CustomerRepository;
import com.sevennstack.autostay.stays.domain.repository.StayRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates customer resolution, room assignment, and stay creation. */
@Service
@Transactional(readOnly = true)
public class StaysUseCase {
    private final CustomerRepository customerRepository;
    private final StayRepository stayRepository;
    private final RoomsUseCase roomsUseCase;
    private final PricingUseCase pricingUseCase;
    private final AuditUserContext auditUserContext;
    private final Clock clock;
    private final ZoneId businessTimeZone;

    /** Creates the stay use case with its internal module contracts.
     *
     * @param customerRepository customer identity persistence
     * @param stayRepository stay persistence
     * @param roomsUseCase room assignment capability
     * @param pricingUseCase historical pricing resolution capability
     * @param auditUserContext transaction-local audit actor context
     * @param clock server clock
     * @param businessTimeZone configured business time zone
     */
    public StaysUseCase(CustomerRepository customerRepository, StayRepository stayRepository,
            RoomsUseCase roomsUseCase, PricingUseCase pricingUseCase, AuditUserContext auditUserContext,
            Clock clock, @Value("${app.business-time-zone}") String businessTimeZone) {
        this.customerRepository = customerRepository;
        this.stayRepository = stayRepository;
        this.roomsUseCase = roomsUseCase;
        this.pricingUseCase = pricingUseCase;
        this.auditUserContext = auditUserContext;
        this.clock = clock;
        this.businessTimeZone = ZoneId.of(businessTimeZone);
    }

    /** Registers an active stay and occupies its room atomically.
     *
     * @param actor authenticated receptionist
     * @param command room, stay shift, and customer identifiers
     * @return created stay with its historical pricing references
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public StayCheckInResult checkIn(AuthenticatedUser actor, CheckInCommand command) {
        requireReceptionist(actor);
        validateCommand(command);
        CustomerIdentifiers identifiers = normalizeIdentifiers(command);
        auditUserContext.setCurrentUser(actor.userId());

        // Lock and occupy the room inside this transaction before persisting its stay.
        Instant checkInAt = clock.instant();
        RoomResult assignedRoom = roomsUseCase.assignDirectly(actor, command.roomId());
        LocalDateTime localCheckIn = LocalDateTime.ofInstant(checkInAt, businessTimeZone);
        var pricing = pricingUseCase.resolveCheckInConfiguration(
                actor, assignedRoom.roomTypeId(), command.stayShiftId(), localCheckIn);
        CustomerIdentity customer = resolveCustomer(identifiers);
        return persistStay(actor, assignedRoom, customer.id(), command.stayShiftId(), null,
                checkInAt, pricing);
    }

    /** Registers an active stay linked to a reservation and occupies its reserved room atomically.
     *
     * @param actor authenticated receptionist
     * @param command persisted reservation values and authorized check-in timestamp
     * @return created stay with its historical pricing references
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public StayCheckInResult checkInReservation(AuthenticatedUser actor, CheckInReservationCommand command) {
        requireReceptionist(actor);
        if (command == null || command.reservationId() <= 0 || command.roomId() <= 0
                || command.customerId() <= 0 || command.stayShiftId() <= 0 || command.checkInAt() == null
                || command.checkInAt().isAfter(clock.instant())) {
            throw new InvalidRequestException();
        }
        auditUserContext.setCurrentUser(actor.userId());

        // Occupy only a reserved room; the reservation use case has already locked and validated its record.
        RoomResult assignedRoom = roomsUseCase.assignReservedForReservation(actor, command.roomId());
        LocalDateTime localCheckIn = LocalDateTime.ofInstant(command.checkInAt(), businessTimeZone);
        StayCheckInConfiguration pricing = pricingUseCase.resolveCheckInConfiguration(
                actor, assignedRoom.roomTypeId(), command.stayShiftId(), localCheckIn);
        return persistStay(actor, assignedRoom, command.customerId(), command.stayShiftId(),
                command.reservationId(), command.checkInAt(), pricing);
    }

    /** Resolves or creates a customer using the same identity rules as check-in.
     *
     * @param actor authenticated receptionist
     * @param command customer identifiers
     * @return resolved customer and identifiers
     */
    @Transactional
    public CustomerIdentity resolveReservationCustomer(AuthenticatedUser actor, CustomerIdentityCommand command) {
        requireReceptionist(actor);
        if (command == null) {
            throw new InvalidRequestException();
        }

        // Keep customer identity persistence owned by the stays module for both check-in and reservations.
        CustomerIdentifiers identifiers = normalizeIdentifiers(command.licensePlate(), command.anonymousCode());
        auditUserContext.setCurrentUser(actor.userId());
        return resolveCustomer(identifiers);
    }

    /** Validates the selected room and stay shift identifiers.
     *
     * @param command check-in command to validate
     */
    private void validateCommand(CheckInCommand command) {
        if (command == null || command.roomId() <= 0 || command.stayShiftId() <= 0) {
            throw new InvalidRequestException();
        }
    }

    /** Normalizes and validates customer identifiers supplied for check-in.
     *
     * @param command check-in command
     * @return validated customer identifiers
     */
    private CustomerIdentifiers normalizeIdentifiers(CheckInCommand command) {
        return normalizeIdentifiers(command.licensePlate(), command.anonymousCode());
    }

    /** Normalizes and validates a pair of customer identifiers.
     *
     * @param suppliedLicensePlate optional vehicle plate
     * @param suppliedAnonymousCode optional anonymous customer code
     * @return normalized identifiers
     */
    private CustomerIdentifiers normalizeIdentifiers(String suppliedLicensePlate, String suppliedAnonymousCode) {
        String licensePlate = trimToNull(suppliedLicensePlate);
        if (licensePlate != null) {
            licensePlate = licensePlate.toUpperCase(Locale.ROOT);
            if (licensePlate.length() < 5 || licensePlate.length() > 10
                    || !licensePlate.matches("[A-Z0-9-]+")) {
                throw new InvalidRequestException("invalid_license_plate");
            }
        }
        String anonymousCode = trimToNull(suppliedAnonymousCode);
        if (anonymousCode != null && anonymousCode.length() > 12) {
            throw new InvalidRequestException("invalid_anonymous_code");
        }
        if (licensePlate == null && anonymousCode == null) {
            throw new InvalidRequestException("customer_identifier_required");
        }
        return new CustomerIdentifiers(licensePlate, anonymousCode);
    }

    /** Finds an existing customer or creates one with the supplied identifiers.
     *
     * @param identifiers validated identifiers
     * @return resolved customer identity
     */
    private CustomerIdentity resolveCustomer(CustomerIdentifiers identifiers) {
        List<CustomerIdentity> matches = customerRepository.findMatching(
                identifiers.licensePlate(), identifiers.anonymousCode());
        if (matches.size() > 1) {
            throw new ConflictException("customer_identifier_conflict");
        }
        if (matches.isEmpty()) {
            int customerId = customerRepository.create(identifiers.licensePlate(), identifiers.anonymousCode());
            return new CustomerIdentity(customerId, identifiers.licensePlate(), identifiers.anonymousCode());
        }

        CustomerIdentity existing = matches.getFirst();
        validateExistingIdentifiers(existing, identifiers);
        String licensePlate = existing.licensePlate() == null
                ? identifiers.licensePlate() : existing.licensePlate();
        String anonymousCode = existing.anonymousCode() == null
                ? identifiers.anonymousCode() : existing.anonymousCode();
        if (!same(existing.licensePlate(), licensePlate) || !same(existing.anonymousCode(), anonymousCode)) {
            boolean attached = customerRepository.attachMissingIdentifiers(existing.id(), licensePlate, anonymousCode);
            if (!attached) {
                throw new ConflictException("customer_identifier_conflict");
            }
        }
        return new CustomerIdentity(existing.id(), licensePlate, anonymousCode);
    }

    /** Persists a stay with the resolved price snapshot and optional reservation link. */
    private StayCheckInResult persistStay(AuthenticatedUser actor, RoomResult room, int customerId,
            int stayShiftId, Integer reservationId, Instant checkInAt, StayCheckInConfiguration pricing) {
        Instant scheduledEndAt = pricing.scheduledEndAt().atZone(businessTimeZone).toInstant();
        int stayId = stayRepository.create(room.id(), customerId, stayShiftId, reservationId,
                actor.userId(), checkInAt, scheduledEndAt, pricing.rateId(), pricing.overtimeRateId(),
                pricing.surchargePercentage());
        return new StayCheckInResult(stayId, room.id(), customerId, stayShiftId,
                checkInAt, scheduledEndAt, pricing.rateId(), pricing.overtimeRateId(),
                pricing.surchargePercentage(), StayStatus.ACTIVE);
    }

    /** Rejects a supplied identifier that conflicts with the matched customer. */
    private void validateExistingIdentifiers(CustomerIdentity existing, CustomerIdentifiers identifiers) {
        if (identifiers.licensePlate() != null && existing.licensePlate() != null
                && !identifiers.licensePlate().equals(existing.licensePlate())) {
            throw new ConflictException("customer_identifier_conflict");
        }
        if (identifiers.anonymousCode() != null && existing.anonymousCode() != null
                && !identifiers.anonymousCode().equals(existing.anonymousCode())) {
            throw new ConflictException("customer_identifier_conflict");
        }
    }

    /** Converts blank optional values to null. */
    private String trimToNull(String value) {
        if (value == null || value.isBlank()) return null;
        return value.strip();
    }

    /** Compares nullable identifier values. */
    private boolean same(String first, String second) {
        if (first == null) return second == null;
        return first.equals(second);
    }

    /** Restricts check-in to reception staff. */
    private void requireReceptionist(AuthenticatedUser actor) {
        if (actor == null || actor.role() != Role.RECEPTIONIST) {
            throw new ForbiddenException();
        }
    }

    /** Holds normalized customer identifiers during check-in. */
    private record CustomerIdentifiers(String licensePlate, String anonymousCode) {
    }
}