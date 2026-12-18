package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.domain.dto.BoardCleaningDetails;
import java.time.Instant;

public record BoardCleaningResponse(int id, String status, Integer housekeeperId, String housekeeperName,
        Instant createdAt, Instant assignedAt, Instant startedAt) {
    public static BoardCleaningResponse from(BoardCleaningDetails cleaning) {
        return cleaning == null ? null : new BoardCleaningResponse(cleaning.id(), cleaning.status(), cleaning.housekeeperId(),
                cleaning.housekeeperName(), cleaning.createdAt(), cleaning.assignedAt(), cleaning.startedAt());
    }
}
