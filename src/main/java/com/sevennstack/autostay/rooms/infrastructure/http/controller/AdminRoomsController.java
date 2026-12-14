package com.sevennstack.autostay.rooms.infrastructure.http.controller;

import com.sevennstack.autostay.rooms.application.usecase.RoomsUseCase;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.CreateRoomRequest;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.UpdateRoomRequest;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.RoomActiveRequest;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.MaintenanceRequest;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.RoomResponse;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.RoomListRequest;
import com.sevennstack.autostay.shared.infrastructure.http.dto.PageResponse;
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
import jakarta.validation.constraints.Positive;
import java.net.URI;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/rooms")
@Tag(name = "Room administration", description = "Administrator-only room catalog. Deletion is logical; operational states are changed only by dedicated workflows.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request or invalid_room_type",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "Missing or expired bearer token",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden: administrator required",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "room_not_found or branch_not_found",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "room_number_taken, garage_number_taken, room_in_use, room_not_available or room_not_in_maintenance",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class AdminRoomsController {
    private final RoomsUseCase roomsUseCase;

    public AdminRoomsController(RoomsUseCase roomsUseCase) {
        this.roomsUseCase = roomsUseCase;
    }

    @GetMapping
    @ApiResponse(responseCode = "200", description = "Filtered page with pagination metadata", useReturnTypeSchema = true)
    @Operation(operationId = "listAdminRooms", summary = "Search and paginate rooms, including inactive rooms",
            description = "Returns content and pagination metadata, not a plain array. Filters combine with AND; q matches number OR garage. Defaults: page=0, size=20, sort=number, direction=ASC. Maximum size=100. Omit active to include both active and inactive rooms. Defaults to the actor's branch; administrators without a branch must supply branchId. An out-of-range page returns empty content with real totals.")
    public PageResponse<RoomResponse> list(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject RoomListRequest request) {
        return PageResponse.from(roomsUseCase.list(actor, request.toQuery(), true).map(RoomResponse::from));
    }

    @GetMapping("/{id}")
    @ApiResponse(responseCode = "200", description = "Room and its catalog associations", useReturnTypeSchema = true)
    @Operation(operationId = "getRoom", summary = "Get a room and its branch, type and private garage association")
    public RoomResponse get(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id) {
        return RoomResponse.from(roomsUseCase.get(actor, id));
    }

    @PostMapping
    @Operation(operationId = "createRoom", summary = "Register an AVAILABLE room",
            description = "Branch, catalog type and private garage are required. Number and garage are unique per branch and case-sensitive. Status cannot be supplied or edited through this catalog.")
    @ApiResponse(responseCode = "201", description = "Room created",
            content = @Content(schema = @Schema(implementation = RoomResponse.class)))
    public ResponseEntity<RoomResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody CreateRoomRequest request) {
        var room = roomsUseCase.create(actor, request.branchId(), request.roomTypeId(), request.number(), request.garageNumber());
        return ResponseEntity.created(URI.create("/api/admin/rooms/" + room.id())).body(RoomResponse.from(room));
    }

    @PutMapping("/{id}")
    @ApiResponse(responseCode = "200", description = "Updated room", useReturnTypeSchema = true)
    @Operation(operationId = "updateRoom", summary = "Update room type, number and garage",
            description = "Does not move the room to another branch or change operational status. Occupied and reserved rooms cannot be edited.")
    public RoomResponse update(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id, @Valid @RequestBody UpdateRoomRequest request) {
        return RoomResponse.from(roomsUseCase.update(actor, id, request.roomTypeId(), request.number(), request.garageNumber()));
    }

    @PatchMapping("/{id}/active")
    @ApiResponse(responseCode = "200", description = "Room with updated active flag", useReturnTypeSchema = true)
    @Operation(operationId = "setRoomActive", summary = "Activate or deactivate a room",
            description = "Inactive rooms are hidden from the board and cannot be assigned. Occupied, reserved or cleaning rooms cannot be deactivated. Repeated requests are idempotent.")
    public RoomResponse active(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id, @Valid @RequestBody RoomActiveRequest request) {
        return RoomResponse.from(roomsUseCase.setActive(actor, id, request.active()));
    }

    @DeleteMapping("/{id}")
    @Operation(operationId = "deleteRoom", summary = "Logically delete a room",
            description = "Equivalent to active=false; preserves its garage association and history. Use PATCH active=true to restore it.")
    @ApiResponse(responseCode = "204", description = "Room deactivated", content = @Content)
    public ResponseEntity<Void> delete(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id) {
        roomsUseCase.setActive(actor, id, false);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/maintenance")
    @ApiResponse(responseCode = "200", description = "Room in maintenance", useReturnTypeSchema = true)
    @Operation(operationId = "startRoomMaintenance", summary = "Take an active AVAILABLE room out of service",
            description = "Requires a nonblank note up to 200 characters. Records actor and transition time atomically.")
    public RoomResponse startMaintenance(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id, @Valid @RequestBody MaintenanceRequest request) {
        return RoomResponse.from(roomsUseCase.startMaintenance(actor, id, request.note()));
    }

    @DeleteMapping("/{id}/maintenance")
    @ApiResponse(responseCode = "200", description = "Room returned to available", useReturnTypeSchema = true)
    @Operation(operationId = "endRoomMaintenance", summary = "Return an active MAINTENANCE room to AVAILABLE",
            description = "Clears the current maintenance note and records the status transition.")
    public RoomResponse endMaintenance(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id) {
        return RoomResponse.from(roomsUseCase.endMaintenance(actor, id));
    }
}
