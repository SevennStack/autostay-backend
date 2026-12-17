package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.application.model.BoardStayResult;
import com.sevennstack.autostay.rooms.domain.enums.ShiftAlert;
import java.time.Instant;

public record BoardStayResponse(int id, String stayShiftCode, Instant checkInAt, Instant scheduledEndAt,
        long remainingSeconds, long overdueSeconds, ShiftAlert alert) {
    public static BoardStayResponse from(BoardStayResult stay) {
        return stay == null ? null : new BoardStayResponse(stay.id(), stay.stayShiftCode(), stay.checkInAt(),
                stay.scheduledEndAt(), stay.remainingSeconds(), stay.overdueSeconds(), stay.alert());
    }
}
