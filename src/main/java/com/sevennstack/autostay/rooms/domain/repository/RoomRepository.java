package com.sevennstack.autostay.rooms.domain.repository;

import com.sevennstack.autostay.rooms.domain.dto.RoomQuery;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.rooms.domain.entity.Room;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import java.time.Instant;
import java.util.Optional;

public interface RoomRepository {
    PageResult<Room> search(RoomQuery query);
    Optional<Room> findById(int id);
    Optional<Room> findByIdForUpdate(int id);
    int create(int branchId, int roomTypeId, String number, String garageNumber, Instant now);
    void save(Room room);
    void recordStatusChange(Room room, RoomStatus previousStatus, int userId);
}
