package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.application.model.BoardRevision;
import java.time.Instant;

public record BoardStreamEvent(int branchId, String revision, Instant serverTime, int shiftAlertMinutes) {
    public static BoardStreamEvent from(BoardRevision revision) {
        return new BoardStreamEvent(revision.branchId(), revision.revision(), revision.serverTime(), revision.shiftAlertMinutes());
    }
}
