package com.sevennstack.autostay.rooms.application.usecase;

import com.sevennstack.autostay.rooms.application.model.BoardPageResult;
import com.sevennstack.autostay.rooms.application.model.BoardReservationResult;
import com.sevennstack.autostay.rooms.application.model.BoardRevision;
import com.sevennstack.autostay.rooms.application.model.BoardRoomResult;
import com.sevennstack.autostay.rooms.application.model.BoardStayResult;
import com.sevennstack.autostay.rooms.application.model.RoomResult;
import com.sevennstack.autostay.reservations.application.service.ReservationConfigurationService;
import com.sevennstack.autostay.rooms.domain.dto.BoardStayDetails;
import com.sevennstack.autostay.rooms.domain.dto.BoardReservationDetails;
import com.sevennstack.autostay.rooms.domain.dto.RoomQuery;
import com.sevennstack.autostay.rooms.domain.enums.ShiftAlert;
import com.sevennstack.autostay.rooms.domain.repository.BranchRepository;
import com.sevennstack.autostay.rooms.domain.repository.RoomBoardRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.service.SystemConfigurationReader;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Builds read-only room-board responses from room and operational projections. */
@Service
@Transactional(readOnly = true)
public class RoomBoardUseCase {
    private final RoomsUseCase roomsUseCase;
    private final RoomBoardRepository roomBoardRepository;
    private final BranchRepository branchRepository;
    private final SystemConfigurationReader systemConfigurationReader;
    private final ReservationConfigurationService reservationConfigurationService;
    private final Clock clock;

    /** Creates the room-board use case.
     *
     * @param roomsUseCase room filters, pagination, and role policy
     * @param roomBoardRepository operational board projection
     * @param branchRepository branch lookup for board subscriptions
     * @param systemConfigurationReader board alert configuration
     * @param reservationConfigurationService configured reservation grace period
     * @param clock server clock
     */
    public RoomBoardUseCase(RoomsUseCase roomsUseCase, RoomBoardRepository roomBoardRepository,
            BranchRepository branchRepository, SystemConfigurationReader systemConfigurationReader,
            ReservationConfigurationService reservationConfigurationService, Clock clock) {
        this.roomsUseCase = roomsUseCase;
        this.roomBoardRepository = roomBoardRepository;
        this.branchRepository = branchRepository;
        this.systemConfigurationReader = systemConfigurationReader;
        this.reservationConfigurationService = reservationConfigurationService;
        this.clock = clock;
    }

    /** Lists a consistent page of rooms with stay, reservation, and cleaning details.
     *
     * @param actor authenticated receptionist or manager
     * @param query room filters and pagination
     * @return room-board page and snapshot timestamp
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public BoardPageResult list(AuthenticatedUser actor, RoomQuery query) {
        if (query == null) {
            throw new InvalidRequestException();
        }
        // Reuse the existing list's role, branch, filter and pagination policy.
        PageResult<RoomResult> rooms = roomsUseCase.list(actor, query, false);
        int branchId = query.branchId() == null ? actor.branchId() : query.branchId();
        int minutes = systemConfigurationReader.requirePositiveInteger("shift_alert_minutes");
        Duration reservationGracePeriod = reservationConfigurationService.getNoShowGracePeriod();
        Instant now = clock.instant();
        Set<Integer> ids = new HashSet<>();
        for (RoomResult room : rooms.content()) {
            ids.add(room.id());
        }
        var details = roomBoardRepository.findDetails(ids);
        List<BoardRoomResult> boardRooms = new ArrayList<>();
        for (RoomResult room : rooms.content()) {
            var detail = details.get(room.id());
            boardRooms.add(new BoardRoomResult(room, detail == null ? null : stay(detail.stay(), now, minutes),
                    detail == null ? null : reservation(detail.reservation(), reservationGracePeriod),
                    detail == null ? null : detail.cleaning()));
        }
        PageResult<BoardRoomResult> boardPage = new PageResult<>(boardRooms, rooms.page(), rooms.size(),
                rooms.totalElements());
        return new BoardPageResult(branchId, now, minutes, boardPage);
    }

    /** Validates access to a room-board event stream.
     *
     * @param actor authenticated user
     * @param requestedBranch requested branch, or null to use the actor's branch
     * @return authorized branch identifier
     */
    public int authorizeStream(AuthenticatedUser actor, Integer requestedBranch) {
        if (actor == null || (actor.role() != Role.RECEPTIONIST && actor.role() != Role.MANAGER)) {
            throw new ForbiddenException();
        }
        Integer branchId = requestedBranch == null ? actor.branchId() : requestedBranch;
        if (actor.role() == Role.RECEPTIONIST && (branchId == null || !branchId.equals(actor.branchId()))) {
            throw new ForbiddenException();
        }
        if (branchId == null || branchId <= 0) {
            throw new InvalidRequestException();
        }
        if (branchRepository.findById(branchId).isEmpty()) {
            throw new ResourceNotFoundException("branch_not_found");
        }
        return branchId;
    }

    /** Produces a revision snapshot for clients that subscribe to board events.
     *
     * @param actor authenticated user
     * @param branchId authorized branch identifier
     * @return board revision and alert timing
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public BoardRevision revision(AuthenticatedUser actor, int branchId) {
        authorizeStream(actor, branchId);
        int minutes = systemConfigurationReader.requirePositiveInteger("shift_alert_minutes");
        Instant now = clock.instant();
        return new BoardRevision(branchId, roomBoardRepository.revision(branchId, now, minutes), now, minutes);
    }

    /** Calculates a stay countdown and its alert state for the shared board snapshot.
     *
     * @param stay persisted stay details
     * @param now snapshot timestamp
     * @param minutes configured alert threshold
     * @return calculated stay details, or null when the room has no active stay
     */
    private BoardStayResult stay(BoardStayDetails stay, Instant now, int minutes) {
        if (stay == null) {
            return null;
        }
        ShiftAlert alert = !now.isBefore(stay.scheduledEndAt()) ? ShiftAlert.EXPIRED
                : !stay.scheduledEndAt().isAfter(now.plus(Duration.ofMinutes(minutes)))
                    ? ShiftAlert.EXPIRING_SOON : ShiftAlert.ON_TIME;
        long remainingSeconds = Math.max(0, Duration.between(now, stay.scheduledEndAt()).getSeconds());
        long remainingMinutes = (remainingSeconds + 30) / 60;
        long overdueSeconds = Math.max(0, Duration.between(stay.scheduledEndAt(), now).getSeconds());
        return new BoardStayResult(stay.id(), stay.maskedPlate(), stay.stayShiftCode(), stay.checkInAt(),
                stay.scheduledEndAt(), remainingSeconds, remainingMinutes, overdueSeconds, alert);
    }

    /** Derives the informational reservation deadline from the agreed arrival grace period.
     *
     * @param reservation pending reservation details
     * @return reservation details with its derived expiration, or null when absent
     */
    private BoardReservationResult reservation(BoardReservationDetails reservation, Duration gracePeriod) {
        if (reservation == null) {
            return null;
        }
        Instant expiresAt = reservation.expectedArrivalAt().plus(gracePeriod);
        return new BoardReservationResult(reservation.id(), reservation.expectedArrivalAt(), expiresAt);
    }
}
