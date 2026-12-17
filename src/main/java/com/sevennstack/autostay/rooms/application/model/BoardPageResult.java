package com.sevennstack.autostay.rooms.application.model;

import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.time.Instant;

public record BoardPageResult(int branchId, Instant serverTime, int shiftAlertMinutes, PageResult<BoardRoomResult> rooms) {
}
