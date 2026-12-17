package com.sevennstack.autostay.rooms.infrastructure.http.controller;

import com.sevennstack.autostay.identity.infrastructure.security.BearerTokenAuthenticationFilter;
import com.sevennstack.autostay.rooms.infrastructure.realtime.RoomBoardStream;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.infrastructure.http.dto.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@Tag(name = "Rooms")
@SecurityRequirement(name = "bearerAuth")
public class RoomBoardEventsController {
    private final RoomBoardStream roomBoardStream;

    public RoomBoardEventsController(RoomBoardStream roomBoardStream) {
        this.roomBoardStream = roomBoardStream;
    }

    @GetMapping(value = "/api/rooms/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Subscribe to branch-scoped room board invalidations",
            description = "Reception and management only. Reception is restricted to its branch; management can select another. Uses Authorization Bearer, never a query token. Events: board-ready, board-changed, heartbeat, session-ended, board-error. On ready/change, reload the filtered REST page from GET /api/rooms. Reconnect always resynchronizes; Last-Event-ID replay is not supported. Session is revalidated on every refresh without registering user activity. See docs/realtime-room-board.md for the wire format and timing settings.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "SSE stream of branch revisions",
                    content = @Content(mediaType = MediaType.TEXT_EVENT_STREAM_VALUE, schema = @Schema(type = "string"))),
            @ApiResponse(responseCode = "400", description = "invalid_request", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "forbidden", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "branch_not_found", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "board_connection_limit", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<SseEmitter> events(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Parameter(hidden = true) @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestParam(required = false) Integer branchId) {
        var emitter = roomBoardStream.open(actor, BearerTokenAuthenticationFilter.extractToken(authorization), branchId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Accel-Buffering", "no").body(emitter);
    }
}
