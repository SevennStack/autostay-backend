package com.sevennstack.autostay.rooms.domain.repository;

import com.sevennstack.autostay.rooms.domain.dto.RoomReadiness;

public interface RoomReadinessRepository {
    RoomReadiness inspect(int roomId);
}
