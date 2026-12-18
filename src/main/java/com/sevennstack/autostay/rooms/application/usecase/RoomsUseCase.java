package com.sevennstack.autostay.rooms.application.usecase;

import com.sevennstack.autostay.rooms.application.model.RoomResult;
import com.sevennstack.autostay.rooms.domain.dto.RoomType;
import com.sevennstack.autostay.rooms.domain.dto.RoomQuery;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.rooms.domain.entity.Room;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.rooms.domain.repository.RoomRepository;
import com.sevennstack.autostay.rooms.domain.repository.RoomReadinessRepository;
import com.sevennstack.autostay.rooms.domain.repository.BranchRepository;
import com.sevennstack.autostay.rooms.domain.repository.RoomTypeRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;

/** Coordinates room state transitions and branch-scoped room operations. */
@Service
@Transactional(readOnly = true)
public class RoomsUseCase {
    private final RoomRepository roomRepository;
    private final BranchRepository branchRepository;
    private final RoomTypeRepository roomTypeRepository;
    private final RoomReadinessRepository roomReadinessRepository;
    private final Clock clock;
    private final GaragesUseCase garagesUseCase;

    /** Creates the room use case with persistence and branch contracts.
     *
     * @param roomRepository room lookup and state persistence
     * @param branchRepository branch validation
     * @param roomTypeRepository room type lookup
     * @param roomReadinessRepository unresolved fault and unfinished cleaning guards
     * @param clock server clock
     */
    public RoomsUseCase(RoomRepository roomRepository, BranchRepository branchRepository,
            RoomTypeRepository roomTypeRepository, RoomReadinessRepository roomReadinessRepository, Clock clock,
            GaragesUseCase garagesUseCase) {
        this.roomRepository = roomRepository;
        this.branchRepository = branchRepository;
        this.roomTypeRepository = roomTypeRepository;
        this.roomReadinessRepository = roomReadinessRepository;
        this.clock = clock;
        this.garagesUseCase = garagesUseCase;
    }

    /** Lists rooms with their type labels for an authorized branch. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<RoomResult> list(AuthenticatedUser actor, RoomQuery query, boolean admin) {
        if (admin) requireAdministrator(actor);
        else requireReader(actor);
        int selectedBranch = resolveBranch(actor, query.branchId());
        PageResult<Room> rooms = roomRepository.search(query.scopedTo(selectedBranch, admin));
        Set<Integer> typeIds = new HashSet<>();
        for (Room room : rooms.content()) {
            typeIds.add(room.getRoomTypeId());
        }
        Map<Integer, String> types = new HashMap<>();
        for (RoomType type : roomTypeRepository.findByIds(typeIds)) {
            types.put(type.id(), type.name());
        }
        List<RoomResult> results = new ArrayList<>();
        for (Room room : rooms.content()) {
            results.add(RoomResult.from(room, types.get(room.getRoomTypeId())));
        }
        return new PageResult<>(results, rooms.page(), rooms.size(), rooms.totalElements());
    }

    public RoomResult get(AuthenticatedUser actor, int id) {
        requireAdministrator(actor);
        return result(find(id, false));
    }

    @Transactional
    public RoomResult create(AuthenticatedUser actor, int branchId, int roomTypeId,
            String number, String garageNumber) {
        requireAdministrator(actor);
        requireBranch(branchId);
        requireType(roomTypeId);
        requireCode(number);
        requireCode(garageNumber);
        garagesUseCase.requireUsable(branchId, garageNumber);
        int id = roomRepository.create(branchId, roomTypeId, number, garageNumber, clock.instant());
        return result(find(id, false));
    }

    /** Updates editable room labels and type. */
    @Transactional
    public RoomResult update(AuthenticatedUser actor, int id, int roomTypeId, String number, String garageNumber) {
        requireAdministrator(actor);
        requireType(roomTypeId);
        requireCode(number);
        requireCode(garageNumber);
        Room room = find(id, true);
        // solo se valida contra el catálogo cuando la habitación cambia de garaje
        if (!garageNumber.equals(room.getGarageNumber())) garagesUseCase.requireUsable(room.getBranchId(), garageNumber);
        var previousStatus = room.getStatus();
        room.edit(roomTypeId, number, garageNumber);
        return saveChange(room, previousStatus, actor);
    }

    /** Enables or disables a room, validating its current lifecycle state. */
    @Transactional
    public RoomResult setActive(AuthenticatedUser actor, int id, boolean active) {
        requireAdministrator(actor);
        Room room = find(id, true);
        var previousStatus = room.getStatus();
        room.setActive(active);
        return saveChange(room, previousStatus, actor);
    }

    /** Starts room maintenance with a required note. */
    @Transactional
    public RoomResult startMaintenance(AuthenticatedUser actor, int id, String note) {
        requireAdministrator(actor);
        if (note == null || note.isBlank() || note.strip().length() > 200) {
            throw new InvalidRequestException();
        }
        Room room = find(id, true);
        var previousStatus = room.getStatus();
        room.startMaintenance(note.strip(), clock.instant());
        return saveChange(room, previousStatus, actor);
    }

    /** Ends maintenance and returns a room to availability. */
    @Transactional
    public RoomResult endMaintenance(AuthenticatedUser actor, int id) {
        requireAdministrator(actor);
        Room room = find(id, true);
        requireReady(room.getId());
        var previousStatus = room.getStatus();
        room.endMaintenance(clock.instant());
        return saveChange(room, previousStatus, actor);
    }

    // Internal integration contract: the stays use case must join this transaction
    // so that stay creation and room assignment commit or roll back together.
    /** Occupies an available room for a direct check-in. */
    @Transactional
    public RoomResult assignDirectly(AuthenticatedUser actor, int id) {
        if (actor == null || actor.role() != Role.RECEPTIONIST) {
            throw new ForbiddenException();
        }
        Room room = find(id, true);
        resolveBranch(actor, room.getBranchId());
        requireReady(room.getId());
        var previousStatus = room.getStatus();
        room.assignDirectly(clock.instant());
        return saveChange(room, previousStatus, actor);
    }

    /** Moves an occupied room to cleaning as part of a successful checkout.
     *
     * @param actor authenticated receptionist
     * @param id room identifier
     * @return room after it enters the cleaning state
     */
    @Transactional
    public RoomResult markCleaningAfterCheckout(AuthenticatedUser actor, int id) {
        if (actor == null || actor.role() != Role.RECEPTIONIST) {
            throw new ForbiddenException();
        }

        // Lock the room so a concurrent operation cannot overwrite checkout's final room state.
        Room room = find(id, true);
        resolveBranch(actor, room.getBranchId());
        var previousStatus = room.getStatus();
        room.markCleaning(clock.instant());
        roomRepository.save(room);
        roomRepository.recordStatusChange(room, previousStatus, actor.userId());
        return result(room);
    }

    /** Reserves an available room for a reservation in the actor's branch.
     *
     * @param actor authenticated receptionist
     * @param id room identifier
     * @return room after reservation
     */
    @Transactional
    public RoomResult reserveForReservation(AuthenticatedUser actor, int id) {
        if (actor == null || actor.role() != Role.RECEPTIONIST) {
            throw new ForbiddenException();
        }

        // Lock the room before changing availability so concurrent reservations cannot claim it twice.
        Room room = find(id, true);
        resolveBranch(actor, room.getBranchId());
        requireReady(room.getId());
        var previousStatus = room.getStatus();
        room.reserve(clock.instant());
        roomRepository.save(room);
        roomRepository.recordStatusChange(room, previousStatus, actor.userId());
        return result(room);
    }

    /** Reads an available room for a reservation quote without changing its state.
     *
     * @param actor authenticated receptionist requesting the quote
     * @param id room identifier
     * @return room and room type in the actor's branch
     */
    @Transactional(readOnly = true)
    public RoomResult getAvailableForReservationQuote(AuthenticatedUser actor, int id) {
        if (actor == null || actor.role() != Role.RECEPTIONIST) {
            throw new ForbiddenException();
        }
        if (id <= 0) {
            throw new InvalidRequestException();
        }

        // Check branch and availability without locking or reserving the room.
        Room room = find(id, false);
        resolveBranch(actor, room.getBranchId());
        if (!room.isActive() || room.getStatus() != RoomStatus.AVAILABLE) {
            throw new ConflictException("room_not_available");
        }
        return result(room);
    }

    /** Releases a reserved room as part of a receptionist reservation cancellation.
     *
     * @param actor authenticated receptionist
     * @param id room identifier
     * @return room after it becomes available
     */
    @Transactional
    public RoomResult releaseForReservation(AuthenticatedUser actor, int id) {
        if (actor == null || actor.role() != Role.RECEPTIONIST) {
            throw new ForbiddenException();
        }

        // Lock the room so cancellation cannot overwrite a concurrent arrival transition.
        Room room = find(id, true);
        resolveBranch(actor, room.getBranchId());
        var previousStatus = room.getStatus();
        room.releaseReservation(clock.instant());
        roomRepository.save(room);
        roomRepository.recordStatusChange(room, previousStatus, actor.userId());
        holdReleasedRoom(room, actor.userId());
        return result(room);
    }

    /** Occupies a reserved room during check-in for its pending reservation.
     *
     * @param actor authenticated receptionist
     * @param id room identifier
     * @return room after it becomes occupied
     */
    @Transactional
    public RoomResult assignReservedForReservation(AuthenticatedUser actor, int id) {
        if (actor == null || actor.role() != Role.RECEPTIONIST) {
            throw new ForbiddenException();
        }

        // Lock the room so a cancellation or no-show cannot release it during arrival.
        Room room = find(id, true);
        resolveBranch(actor, room.getBranchId());
        requireReady(room.getId());
        var previousStatus = room.getStatus();
        room.occupyReserved(clock.instant());
        roomRepository.save(room);
        roomRepository.recordStatusChange(room, previousStatus, actor.userId());
        return result(room);
    }

    /** Releases a reserved room for a system-processed reservation no-show.
     *
     * @param id room identifier
     * @return room after it becomes available
     */
    @Transactional
    public RoomResult releaseForNoShow(int id) {
        Room room = find(id, true);
        var previousStatus = room.getStatus();
        room.releaseReservation(clock.instant());
        roomRepository.save(room);
        // A system no-show has no human user; the audit context and history user are intentionally null.
        roomRepository.recordStatusChange(room, previousStatus, null);
        holdReleasedRoom(room, null);
        return result(room);
    }

    /** Internal coordination boundary: lock the room before its task/report. */
    @Transactional(propagation = Propagation.MANDATORY)
    public RoomResult lockForHousekeeping(AuthenticatedUser actor, int id) {
        if (actor == null || (actor.role() != Role.HOUSEKEEPER && actor.role() != Role.MANAGER
                && actor.role() != Role.ADMINISTRATOR && actor.role() != Role.RECEPTIONIST)) {
            throw new ForbiddenException();
        }
        if (id <= 0) throw new InvalidRequestException();
        Room room = find(id, true);
        requireHousekeepingBranch(actor, room.getBranchId());
        return result(room);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public RoomResult holdForReportedFault(AuthenticatedUser actor, int id, String description) {
        if (actor == null || actor.role() != Role.HOUSEKEEPER) throw new ForbiddenException();
        Room room = find(id, true);
        requireHousekeepingBranch(actor, room.getBranchId());
        var previousStatus = room.getStatus();
        room.holdForFault(description.substring(0, Math.min(description.length(), 200)), clock.instant());
        return saveChange(room, previousStatus, actor);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public RoomResult confirmHousekeepingCleaning(AuthenticatedUser actor, int id) {
        if (actor == null || actor.role() != Role.HOUSEKEEPER) throw new ForbiddenException();
        Room room = find(id, true);
        requireHousekeepingBranch(actor, room.getBranchId());
        var readiness = roomReadinessRepository.inspect(id);
        if (readiness.openCleaningTask()) throw new ConflictException("room_not_ready");
        var previousStatus = room.getStatus();
        room.confirmCleaning(readiness.unresolvedFault(), readiness.faultNote(), clock.instant());
        return saveChange(room, previousStatus, actor);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public RoomResult confirmHousekeepingRepair(AuthenticatedUser actor, int id) {
        if (actor == null || (actor.role() != Role.MANAGER && actor.role() != Role.ADMINISTRATOR)) {
            throw new ForbiddenException();
        }
        Room room = find(id, true);
        requireHousekeepingBranch(actor, room.getBranchId());
        var readiness = roomReadinessRepository.inspect(id);
        var previousStatus = room.getStatus();
        room.confirmRepair(readiness.unresolvedFault(), readiness.openCleaningTask(), clock.instant());
        return saveChange(room, previousStatus, actor);
    }

    private void holdReleasedRoom(Room room, Integer actorId) {
        var readiness = roomReadinessRepository.inspect(room.getId());
        if (readiness.unresolvedFault()) {
            var previous = room.getStatus();
            room.holdForFault(readiness.faultNote(), clock.instant());
            roomRepository.save(room);
            if (previous != room.getStatus()) roomRepository.recordStatusChange(room, previous, actorId);
        }
    }

    private void requireReady(int roomId) {
        var readiness = roomReadinessRepository.inspect(roomId);
        if (readiness.unresolvedFault() || readiness.openCleaningTask()) throw new ConflictException("room_not_available");
    }

    private void requireHousekeepingBranch(AuthenticatedUser actor, int branchId) {
        if (actor.role() != Role.ADMINISTRATOR && !Integer.valueOf(branchId).equals(actor.branchId())) {
            throw new ForbiddenException();
        }
    }

    /** Persists a room change and records a history row when its status changed.
     *
     * @param room changed room
     * @param previousStatus room status before the operation
     * @param actor authenticated user performing the change
     * @return persisted room result
     */
    private RoomResult saveChange(Room room, RoomStatus previousStatus, AuthenticatedUser actor) {
        roomRepository.save(room);
        if (previousStatus != room.getStatus()) {
            roomRepository.recordStatusChange(room, previousStatus, actor.userId());
        }
        return result(room);
    }

    private Room find(int id, boolean lock) {
        var room = lock ? roomRepository.findByIdForUpdate(id) : roomRepository.findById(id);
        if (room.isEmpty()) {
            throw new ResourceNotFoundException("room_not_found");
        }
        return room.get();
    }

    private RoomResult result(Room room) {
        var type = roomTypeRepository.findById(room.getRoomTypeId());
        if (type.isEmpty()) {
            throw new ResourceNotFoundException("room_type_not_found");
        }
        return RoomResult.from(room, type.get().name());
    }

    private int resolveBranch(AuthenticatedUser actor, Integer requested) {
        Integer branchId = requested == null ? actor.branchId() : requested;
        if (actor.role() == Role.RECEPTIONIST && (branchId == null || !branchId.equals(actor.branchId()))) {
            throw new ForbiddenException();
        }
        if (branchId == null || branchId <= 0) throw new InvalidRequestException();
        requireBranch(branchId);
        return branchId;
    }

    private void requireBranch(int branchId) {
        if (branchRepository.findById(branchId).isEmpty()) throw new ResourceNotFoundException("branch_not_found");
    }

    private void requireType(int roomTypeId) {
        if (roomTypeRepository.findById(roomTypeId).isEmpty()) throw new InvalidRequestException("invalid_room_type");
    }

    private void requireCode(String value) {
        if (value == null || !value.matches("[A-Za-z0-9-]{1,10}")) throw new InvalidRequestException();
    }

    private void requireAdministrator(AuthenticatedUser actor) {
        if (actor == null || actor.role() != Role.ADMINISTRATOR) throw new ForbiddenException();
    }

    private void requireReader(AuthenticatedUser actor) {
        if (actor == null || (actor.role() != Role.ADMINISTRATOR && actor.role() != Role.MANAGER
                && actor.role() != Role.RECEPTIONIST)) throw new ForbiddenException();
    }
}
