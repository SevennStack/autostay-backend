package com.sevennstack.autostay.rooms.infrastructure.http.controller;

import com.sevennstack.autostay.rooms.application.usecase.RoomBoardUseCase;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.BoardPageResponse;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.RoomListRequest;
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
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Rooms", description = "Read-only room board for administrators, managers and receptionists.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request: supply a valid branchId when the actor has no branch",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "Missing or expired bearer token",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden: unauthorized role or branch",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "branch_not_found",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class RoomsController {
    private final RoomBoardUseCase roomBoardUseCase;

    public RoomsController(RoomBoardUseCase roomBoardUseCase) {
        this.roomBoardUseCase = roomBoardUseCase;
    }

    @GetMapping("/api/rooms")
    @ApiResponse(responseCode = "200", description = "Filtered page of active board rooms", useReturnTypeSchema = true)
    @Operation(operationId = "listBoardRooms", summary = "Search and paginate active rooms and their operational state",
            description = "Returns content, pagination, branchId, serverTime and configured shiftAlertMinutes. Defaults: page=0, size=20, sort=number, direction=ASC; maximum size=100. The same filters as administration apply, but active=false is invalid. Filters combine with AND; q matches number OR garage. Defaults to the actor's branch. Receptionists can only query their own branch; managers and administrators can select another branch. Includes masked active-stay plate, shift aliases and countdown, pending reservation with expiresAt (expectedArrivalAt plus 20 minutes), and open cleaning task; reading this endpoint does not change reservation status. Reception and management may subscribe to /api/rooms/events and refetch this page on board-ready/board-changed.")
    public ResponseEntity<BoardPageResponse> board(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject RoomListRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                BoardPageResponse.from(roomBoardUseCase.list(actor, request.toQuery())));
    }

}
