package com.sevennstack.autostay.rooms.application.model;

import java.time.Instant;

public record BoardRevision(int branchId, String revision, Instant serverTime, int shiftAlertMinutes) {
}
