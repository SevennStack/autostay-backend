package com.sevennstack.autostay.rooms.application.usecase;

import com.sevennstack.autostay.rooms.application.model.BoardPageResult;
import com.sevennstack.autostay.rooms.application.model.BoardRevision;
import com.sevennstack.autostay.rooms.application.model.BoardRoomResult;
import com.sevennstack.autostay.rooms.application.model.BoardStayResult;
import com.sevennstack.autostay.rooms.application.model.RoomResult;
import com.sevennstack.autostay.rooms.domain.dto.BoardStayDetails;
import com.sevennstack.autostay.rooms.domain.dto.RoomQuery;
import com.sevennstack.autostay.rooms.domain.enums.ShiftAlert;
import com.sevennstack.autostay.rooms.domain.repository.BranchRepository;
import com.sevennstack.autostay.rooms.domain.repository.RoomBoardRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.service.SystemConfigurationReader;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RoomBoardUseCase {
    private final RoomsUseCase roomsUseCase;
    private final RoomBoardRepository roomBoardRepository;
    private final BranchRepository branchRepository;
    private final SystemConfigurationReader systemConfigurationReader;
    private final Clock clock;

    public RoomBoardUseCase(RoomsUseCase roomsUseCase, RoomBoardRepository roomBoardRepository,
            BranchRepository branchRepository, SystemConfigurationReader systemConfigurationReader, Clock clock) {
        this.roomsUseCase = roomsUseCase;
        this.roomBoardRepository = roomBoardRepository;
        this.branchRepository = branchRepository;
        this.systemConfigurationReader = systemConfigurationReader;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public BoardPageResult list(AuthenticatedUser actor, RoomQuery query) {
        if (query == null) throw new InvalidRequestException();
        // Reuse the existing list's role, branch, filter and pagination policy.
        var rooms = roomsUseCase.list(actor, query, false);
        int branchId = query.branchId() == null ? actor.branchId() : query.branchId();
        int minutes = systemConfigurationReader.requirePositiveInteger("shift_alert_minutes");
        Instant now = clock.instant();
        var ids = rooms.content().stream().map(RoomResult::id).collect(Collectors.toSet());
        var details = roomBoardRepository.findDetails(ids);
        return new BoardPageResult(branchId, now, minutes, rooms.map(room -> {
            var detail = details.get(room.id());
            return new BoardRoomResult(room, detail == null ? null : stay(detail.stay(), now, minutes),
                    detail == null ? null : detail.reservation(), detail == null ? null : detail.cleaning());
        }));
    }

    public int authorizeStream(AuthenticatedUser actor, Integer requestedBranch) {
        if (actor == null || (actor.role() != Role.RECEPTIONIST && actor.role() != Role.MANAGER)) {
            throw new ForbiddenException();
        }
        Integer branchId = requestedBranch == null ? actor.branchId() : requestedBranch;
        if (actor.role() == Role.RECEPTIONIST && (branchId == null || !branchId.equals(actor.branchId()))) {
            throw new ForbiddenException();
        }
        if (branchId == null || branchId <= 0) throw new InvalidRequestException();
        if (branchRepository.findById(branchId).isEmpty()) throw new ResourceNotFoundException("branch_not_found");
        return branchId;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public BoardRevision revision(AuthenticatedUser actor, int branchId) {
        authorizeStream(actor, branchId);
        int minutes = systemConfigurationReader.requirePositiveInteger("shift_alert_minutes");
        Instant now = clock.instant();
        return new BoardRevision(branchId, roomBoardRepository.revision(branchId, now, minutes), now, minutes);
    }

    private BoardStayResult stay(BoardStayDetails stay, Instant now, int minutes) {
        if (stay == null) return null;
        ShiftAlert alert = !now.isBefore(stay.scheduledEndAt()) ? ShiftAlert.EXPIRED
                : !stay.scheduledEndAt().isAfter(now.plus(Duration.ofMinutes(minutes)))
                    ? ShiftAlert.EXPIRING_SOON : ShiftAlert.ON_TIME;
        return new BoardStayResult(stay.id(), stay.stayShiftCode(), stay.checkInAt(), stay.scheduledEndAt(),
                Math.max(0, Duration.between(now, stay.scheduledEndAt()).getSeconds()),
                Math.max(0, Duration.between(stay.scheduledEndAt(), now).getSeconds()), alert);
    }
}
