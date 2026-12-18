package com.sevennstack.autostay.rooms.domain.repository;

import com.sevennstack.autostay.rooms.domain.dto.RoomQuery;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.rooms.domain.entity.Room;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import java.time.Instant;
import java.util.Optional;

/** Defines room persistence and operational status-history operations. */
public interface RoomRepository {
    PageResult<Room> search(RoomQuery query);
    Optional<Room> findById(int id);
    Optional<Room> findByIdForUpdate(int id);
    int create(int branchId, int roomTypeId, String number, String garageNumber, Instant now);
    void save(Room room);
    /** Records a status transition, with a null user for system-generated events.
     *
     * @param room room after transition
     * @param previousStatus prior room status
     * @param userId authenticated actor, or null for a system event
     */
    void recordStatusChange(Room room, RoomStatus previousStatus, Integer userId);
}
