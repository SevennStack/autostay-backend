package com.sevennstack.autostay.rooms.domain.dto;

import java.time.Instant;

public record BoardCleaningDetails(int id, String status, Integer housekeeperId, String housekeeperName,
        Instant createdAt, Instant assignedAt, Instant startedAt) {
}
