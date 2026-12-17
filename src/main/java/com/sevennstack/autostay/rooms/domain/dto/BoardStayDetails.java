package com.sevennstack.autostay.rooms.domain.dto;

import java.time.Instant;

public record BoardStayDetails(int id, String stayShiftCode, Instant checkInAt, Instant scheduledEndAt) {
}
