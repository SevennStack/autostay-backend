package com.sevennstack.autostay.rooms.domain.dto;

public record RoomReadiness(boolean unresolvedFault, boolean openCleaningTask, String faultNote) {
}
