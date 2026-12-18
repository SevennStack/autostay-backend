package com.sevennstack.autostay.rooms.infrastructure.http.dto;

import com.sevennstack.autostay.rooms.application.model.BoardPageResult;
import com.sevennstack.autostay.shared.infrastructure.http.dto.PageResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

public record BoardPageResponse(List<BoardRoomResponse> content, int page, int size, long totalElements,
        long totalPages, boolean first, boolean last, int branchId,
        @Schema(description = "UTC server time shared by all countdowns in this snapshot") Instant serverTime,
        @Schema(description = "Expiring-soon threshold read from system_configuration") int shiftAlertMinutes) {
    public static BoardPageResponse from(BoardPageResult result) {
        var page = PageResponse.from(result.rooms().map(BoardRoomResponse::from));
        return new BoardPageResponse(page.content(), page.page(), page.size(), page.totalElements(), page.totalPages(),
                page.first(), page.last(), result.branchId(), result.serverTime(), result.shiftAlertMinutes());
    }
}
