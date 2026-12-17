package com.sevennstack.autostay.rooms.application.model;

import com.sevennstack.autostay.rooms.domain.enums.ShiftAlert;
import java.time.Instant;

public record BoardStayResult(int id, String stayShiftCode, Instant checkInAt, Instant scheduledEndAt,
        long remainingSeconds, long overdueSeconds, ShiftAlert alert) {
}
