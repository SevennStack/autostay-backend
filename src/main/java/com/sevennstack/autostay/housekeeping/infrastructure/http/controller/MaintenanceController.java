package com.sevennstack.autostay.housekeeping.infrastructure.http.controller;

import com.sevennstack.autostay.housekeeping.application.usecase.HousekeepingUseCase;
import com.sevennstack.autostay.housekeeping.infrastructure.http.dto.MaintenanceRoomResponse;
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
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Owns repair orchestration while retaining the existing administrator route and response shape. */
@RestController
@Tag(name = "Room administration")
@SecurityRequirement(name = "bearerAuth")
public class MaintenanceController {
    private final HousekeepingUseCase housekeepingUseCase;

    public MaintenanceController(HousekeepingUseCase housekeepingUseCase) {
        this.housekeepingUseCase = housekeepingUseCase;
    }

    @DeleteMapping("/api/admin/rooms/{id}/maintenance")
    @Operation(operationId = "endRoomMaintenance", summary = "Confirm repair and reconcile room readiness",
            description = "Administrator only. Resolves outstanding fault reports and records actor/time. Returns AVAILABLE only when no cleaning task remains open; otherwise keeps MAINTENANCE until the assigned housekeeper completes cleaning. No deletion of history.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Repair confirmed; actual room status is returned", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "invalid_request", content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "forbidden", content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "room_not_found", content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "room_not_in_maintenance", content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<MaintenanceRoomResponse> endMaintenance(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor, @PathVariable int id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(MaintenanceRoomResponse.from(
                housekeepingUseCase.endMaintenance(actor, id)));
    }
}
