package com.sevennstack.autostay.rooms.application.usecase;

import com.sevennstack.autostay.rooms.application.model.RoomResult;
import com.sevennstack.autostay.rooms.domain.dto.RoomType;
import com.sevennstack.autostay.rooms.domain.dto.RoomQuery;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.rooms.domain.entity.Room;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.rooms.domain.repository.RoomRepository;
import com.sevennstack.autostay.rooms.domain.repository.BranchRepository;
import com.sevennstack.autostay.rooms.domain.repository.RoomTypeRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import java.time.Clock;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

@Service
@Transactional(readOnly = true)
public class RoomsUseCase {
    private final RoomRepository roomRepository;
    private final BranchRepository branchRepository;
    private final RoomTypeRepository roomTypeRepository;
    private final Clock clock;

    public RoomsUseCase(RoomRepository roomRepository, BranchRepository branchRepository,
            RoomTypeRepository roomTypeRepository, Clock clock) {
        this.roomRepository = roomRepository;
        this.branchRepository = branchRepository;
        this.roomTypeRepository = roomTypeRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<RoomResult> list(AuthenticatedUser actor, RoomQuery query, boolean admin) {
        if (admin) requireAdministrator(actor);
        else requireReader(actor);
        int selectedBranch = resolveBranch(actor, query.branchId());
        PageResult<Room> rooms = roomRepository.search(query.scopedTo(selectedBranch, admin));
        var typeIds = rooms.content().stream().map(Room::getRoomTypeId).collect(Collectors.toSet());
        Map<Integer, String> types = roomTypeRepository.findByIds(typeIds).stream()
                .collect(Collectors.toMap(RoomType::id, RoomType::name));
        return rooms.map(room -> RoomResult.from(room, types.get(room.getRoomTypeId())));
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
        int id = roomRepository.create(branchId, roomTypeId, number, garageNumber, clock.instant());
        return result(find(id, false));
    }

    @Transactional
    public RoomResult update(AuthenticatedUser actor, int id, int roomTypeId, String number, String garageNumber) {
        requireAdministrator(actor);
        requireType(roomTypeId);
        requireCode(number);
        requireCode(garageNumber);
        return change(id, actor, room -> room.edit(roomTypeId, number, garageNumber));
    }

    @Transactional
    public RoomResult setActive(AuthenticatedUser actor, int id, boolean active) {
        requireAdministrator(actor);
        return change(id, actor, room -> room.setActive(active));
    }

    @Transactional
    public RoomResult startMaintenance(AuthenticatedUser actor, int id, String note) {
        requireAdministrator(actor);
        if (note == null || note.isBlank() || note.strip().length() > 200) {
            throw new InvalidRequestException();
        }
        return change(id, actor, room -> room.startMaintenance(note.strip(), clock.instant()));
    }

    @Transactional
    public RoomResult endMaintenance(AuthenticatedUser actor, int id) {
        requireAdministrator(actor);
        return change(id, actor, room -> room.endMaintenance(clock.instant()));
    }

    // Internal integration contract: the stays use case must join this transaction
    // so that stay creation and room assignment commit or roll back together.
    @Transactional
    public RoomResult assignDirectly(AuthenticatedUser actor, int id) {
        if (actor == null || actor.role() != Role.RECEPTIONIST) throw new ForbiddenException();
        return change(id, actor, room -> {
            resolveBranch(actor, room.getBranchId());
            room.assignDirectly(clock.instant());
        });
    }

    private RoomResult change(int id, AuthenticatedUser actor, Consumer<Room> action) {
        Room room = find(id, true);
        var previousStatus = room.getStatus();
        action.accept(room);
        roomRepository.save(room);
        if (previousStatus != room.getStatus()) {
            roomRepository.recordStatusChange(room, previousStatus, actor.userId());
        }
        return result(room);
    }

    private Room find(int id, boolean lock) {
        return (lock ? roomRepository.findByIdForUpdate(id) : roomRepository.findById(id))
                .orElseThrow(() -> new ResourceNotFoundException("room_not_found"));
    }

    private RoomResult result(Room room) {
        String type = roomTypeRepository.findById(room.getRoomTypeId()).orElseThrow().name();
        return RoomResult.from(room, type);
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
