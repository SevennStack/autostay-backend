package com.sevennstack.autostay.housekeeping.application.usecase;

import com.sevennstack.autostay.housekeeping.application.event.CleaningQueueChanged;
import com.sevennstack.autostay.housekeeping.application.model.CleaningTaskResult;
import com.sevennstack.autostay.housekeeping.application.model.FaultReportResult;
import com.sevennstack.autostay.housekeeping.domain.dto.CleaningTaskQuery;
import com.sevennstack.autostay.housekeeping.domain.dto.FaultReportQuery;
import com.sevennstack.autostay.housekeeping.domain.dto.HousekeepingListQuery;
import com.sevennstack.autostay.housekeeping.domain.dto.HousekeepingRoom;
import com.sevennstack.autostay.housekeeping.domain.entity.CleaningTask;
import com.sevennstack.autostay.housekeeping.domain.entity.FaultReport;
import com.sevennstack.autostay.housekeeping.domain.enums.FaultPriority;
import com.sevennstack.autostay.housekeeping.domain.enums.FaultStatus;
import com.sevennstack.autostay.housekeeping.domain.repository.CleaningTaskRepository;
import com.sevennstack.autostay.housekeeping.domain.repository.FaultReportRepository;
import com.sevennstack.autostay.housekeeping.domain.repository.HousekeepingRoomRepository;
import com.sevennstack.autostay.identity.application.usecase.HousekeepingStaffUseCase;
import com.sevennstack.autostay.rooms.application.model.RoomResult;
import com.sevennstack.autostay.rooms.application.usecase.RoomsUseCase;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import java.time.Clock;
import java.time.ZoneId;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class HousekeepingUseCase {
    private final CleaningTaskRepository cleaningTaskRepository;
    private final FaultReportRepository faultReportRepository;
    private final HousekeepingRoomRepository housekeepingRoomRepository;
    private final HousekeepingStaffUseCase housekeepingStaffUseCase;
    private final RoomsUseCase roomsUseCase;
    private final Clock clock;
    private final ZoneId businessTimeZone;
    private final ApplicationEventPublisher events;

    public HousekeepingUseCase(CleaningTaskRepository cleaningTaskRepository, FaultReportRepository faultReportRepository,
            HousekeepingRoomRepository housekeepingRoomRepository, HousekeepingStaffUseCase housekeepingStaffUseCase,
            RoomsUseCase roomsUseCase, Clock clock, @Value("${app.business-time-zone}") String businessTimeZone,
            ApplicationEventPublisher events) {
        this.cleaningTaskRepository = cleaningTaskRepository;
        this.faultReportRepository = faultReportRepository;
        this.housekeepingRoomRepository = housekeepingRoomRepository;
        this.housekeepingStaffUseCase = housekeepingStaffUseCase;
        this.roomsUseCase = roomsUseCase;
        this.clock = clock;
        this.businessTimeZone = ZoneId.of(businessTimeZone);
        this.events = events;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public CleaningTaskResult createAfterCheckout(AuthenticatedUser actor, int stayId, int roomId) {
        require(actor, Role.RECEPTIONIST);
        if (stayId <= 0 || roomId <= 0) throw new InvalidRequestException();
        var room = roomsUseCase.lockForHousekeeping(actor, roomId);
        if (room.status() != RoomStatus.CLEANING || !cleaningTaskRepository.completedStayMatches(stayId, roomId)) {
            throw new ConflictException("cleaning_checkout_required");
        }
        var existing = cleaningTaskRepository.findByStay(stayId);
        if (existing.isPresent()) return taskResult(existing.get().getId());
        cleaningTaskRepository.lockAssignmentScope(room.branchId());
        int id = cleaningTaskRepository.create(roomId, stayId, null, clock.instant());
        dispatchQueue(room.branchId());
        return taskResult(id);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<CleaningTaskResult> tasks(AuthenticatedUser actor, CleaningTaskQuery query, boolean mine) {
        require(actor, mine ? Role.HOUSEKEEPER : Role.MANAGER);
        if (query == null) throw new InvalidRequestException();
        if (mine && query.housekeeperId() != null && query.housekeeperId() != actor.userId()) throw new ForbiddenException();
        var today = clock.instant().atZone(businessTimeZone).toLocalDate();
        return cleaningTaskRepository.search(actor.branchId(), mine ? Integer.valueOf(actor.userId()) : query.housekeeperId(), query,
                today.atStartOfDay(businessTimeZone).toInstant(), today.plusDays(1).atStartOfDay(businessTimeZone).toInstant())
                .map(CleaningTaskResult::from);
    }

    @Transactional
    public CleaningTaskResult assign(AuthenticatedUser actor, int id, int housekeeperId) {
        require(actor, Role.MANAGER);
        var reference = task(id, false);
        var room = roomsUseCase.lockForHousekeeping(actor, reference.getRoomId());
        cleaningTaskRepository.lockAssignmentScope(room.branchId());
        var task = task(id, true);
        var staff = housekeepingStaffUseCase.requireAssignable(actor, housekeeperId);
        task.assign(staff.id(), actor.userId(), clock.instant());
        cleaningTaskRepository.save(task);
        events.publishEvent(new CleaningQueueChanged(room.branchId(), staff.id()));
        return taskResult(id);
    }

    @Transactional
    public CleaningTaskResult start(AuthenticatedUser actor, int id) {
        require(actor, Role.HOUSEKEEPER);
        var reference = task(id, false);
        var room = roomsUseCase.lockForHousekeeping(actor, reference.getRoomId());
        var task = task(id, true);
        requireAssignee(actor, task);
        task.start(clock.instant());
        requireCleaningRoom(room);
        cleaningTaskRepository.save(task);
        events.publishEvent(new CleaningQueueChanged(room.branchId(), null));
        return taskResult(id);
    }

    @Transactional
    public CleaningTaskResult complete(AuthenticatedUser actor, int id, String notes) {
        require(actor, Role.HOUSEKEEPER);
        notes = optionalText(notes, 300);
        var reference = task(id, false);
        var room = roomsUseCase.lockForHousekeeping(actor, reference.getRoomId());
        var task = task(id, true);
        requireAssignee(actor, task);
        task.complete(notes, clock.instant());
        requireCleaningRoom(room);
        cleaningTaskRepository.save(task);
        roomsUseCase.confirmHousekeepingCleaning(actor, task.getRoomId());
        cleaningTaskRepository.lockAssignmentScope(room.branchId());
        dispatchQueue(room.branchId());
        return taskResult(id);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<HousekeepingRoom> rooms(AuthenticatedUser actor, HousekeepingListQuery query) {
        require(actor, Role.HOUSEKEEPER);
        if (query == null) throw new InvalidRequestException();
        query.requireSort(Set.of("id", "number", "roomType"));
        return housekeepingRoomRepository.search(actor.branchId(), query);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<FaultReportResult> faults(AuthenticatedUser actor, FaultReportQuery query, boolean mine) {
        require(actor, mine ? Role.HOUSEKEEPER : Role.MANAGER);
        if (query == null) throw new InvalidRequestException();
        return faultReportRepository.search(actor.branchId(), mine ? Integer.valueOf(actor.userId()) : null, query).map(FaultReportResult::from);
    }

    @Transactional
    public FaultReportResult reportFault(AuthenticatedUser actor, int roomId, FaultPriority priority, String description) {
        require(actor, Role.HOUSEKEEPER);
        if (roomId <= 0 || priority == null || description == null || description.isBlank()) throw new InvalidRequestException();
        description = optionalText(description, 500);
        var room = roomsUseCase.lockForHousekeeping(actor, roomId);
        if (!room.active()) throw new ConflictException("room_inactive");
        if (faultReportRepository.hasUnresolved(roomId)) throw new ConflictException("fault_already_open");
        int id = faultReportRepository.create(roomId, actor.userId(), description, priority, clock.instant());
        roomsUseCase.holdForReportedFault(actor, roomId, description);
        return faultResult(id);
    }

    @Transactional
    public FaultReportResult updateFault(AuthenticatedUser actor, int id, FaultStatus next, String notes) {
        require(actor, Role.MANAGER);
        if (next == null) throw new InvalidRequestException();
        notes = optionalText(notes, 500);
        var reference = fault(id, false);
        roomsUseCase.lockForHousekeeping(actor, reference.getRoomId());
        var report = fault(id, true);
        report.updateStatus(next, actor.userId(), clock.instant(), notes);
        faultReportRepository.save(report);
        if (next == FaultStatus.RESOLVED) roomsUseCase.confirmHousekeepingRepair(actor, report.getRoomId());
        return faultResult(id);
    }

    /** Existing administrator endpoint resolves fault records and room readiness in one transaction. */
    @Transactional
    public RoomResult endMaintenance(AuthenticatedUser actor, int roomId) {
        if (actor == null || actor.role() != Role.ADMINISTRATOR) throw new ForbiddenException();
        var room = roomsUseCase.lockForHousekeeping(actor, roomId);
        if (!room.active() || room.status() != RoomStatus.MAINTENANCE) throw new ConflictException("room_not_in_maintenance");
        faultReportRepository.resolveForRoom(roomId, actor.userId(), clock.instant());
        return roomsUseCase.confirmHousekeepingRepair(actor, roomId);
    }

    private CleaningTask task(int id, boolean lock) {
        if (id <= 0) throw new InvalidRequestException();
        return cleaningTaskRepository.findById(id, lock)
                .orElseThrow(() -> new ResourceNotFoundException("cleaning_task_not_found"));
    }

    private FaultReport fault(int id, boolean lock) {
        if (id <= 0) throw new InvalidRequestException();
        return faultReportRepository.findById(id, lock)
                .orElseThrow(() -> new ResourceNotFoundException("fault_report_not_found"));
    }

    private CleaningTaskResult taskResult(int id) { return CleaningTaskResult.from(cleaningTaskRepository.details(id)); }
    private FaultReportResult faultResult(int id) { return FaultReportResult.from(faultReportRepository.details(id)); }

    private void requireAssignee(AuthenticatedUser actor, CleaningTask task) {
        if (!Integer.valueOf(actor.userId()).equals(task.getHousekeeperId())) throw new ForbiddenException();
    }

    private void requireCleaningRoom(RoomResult room) {
        if (room.status() != RoomStatus.CLEANING && room.status() != RoomStatus.MAINTENANCE) {
            throw new ConflictException("room_not_cleaning");
        }
    }

    private void require(AuthenticatedUser actor, Role role) {
        if (actor == null || actor.userId() <= 0 || actor.role() != role || actor.branchId() == null || actor.branchId() <= 0) {
            throw new ForbiddenException();
        }
    }

    private String optionalText(String text, int maximum) {
        if (text == null || text.isBlank()) return null;
        if (text.strip().length() > maximum) throw new InvalidRequestException();
        return text.strip();
    }

    /**
     * Hands queued tasks, oldest first, to housekeepers with no open task. Runs inside the caller's
     * transaction after it locked the branch assignment scope, so concurrent check-outs and completions
     * cannot give two rooms to the same person. Tasks stay PENDING while nobody is free.
     */
    private void dispatchQueue(int branchId) {
        boolean anyAssigned = false;
        while (true) {
            var taskId = cleaningTaskRepository.oldestQueued(branchId);
            if (taskId.isEmpty()) break;
            var free = housekeepingStaffUseCase.freeForQueue(branchId);
            if (free.isEmpty()) break;
            var task = task(taskId.get(), true);
            task.assignFromQueue(free.get().id(), clock.instant());
            cleaningTaskRepository.save(task);
            events.publishEvent(new CleaningQueueChanged(branchId, free.get().id()));
            anyAssigned = true;
        }
        if (!anyAssigned) events.publishEvent(new CleaningQueueChanged(branchId, null));
    }
}
