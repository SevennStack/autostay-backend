package com.sevennstack.autostay.rooms.infrastructure.http.controller;

import com.sevennstack.autostay.rooms.application.usecase.GaragesUseCase;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.GarageRequest;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.GarageResponse;
import com.sevennstack.autostay.rooms.infrastructure.http.dto.GarageUpdateRequest;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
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
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Validated
@RequestMapping("/api/admin/garages")
@Tag(name = "Garage administration", description = "Administrator-only garage catalog per branch. Rooms pick their private garage from it.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden: administrator required",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "branch_not_found or garage_not_found",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "garage_code_taken or garage_in_use",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class AdminGaragesController {
    private final GaragesUseCase garagesUseCase;

    public AdminGaragesController(GaragesUseCase garagesUseCase) {
        this.garagesUseCase = garagesUseCase;
    }

    @GetMapping
    @Operation(operationId = "listGarages", summary = "List the garages of a branch with the room that uses each one")
    public List<GarageResponse> list(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) @Positive Integer branchId) {
        // sin branchId se usa la sucursal del administrador, si tiene una
        Integer branch = branchId != null ? branchId : actor.branchId();
        if (branch == null) throw new InvalidRequestException();
        return garagesUseCase.list(actor, branch).stream().map(GarageResponse::from).toList();
    }

    @PostMapping
    @Operation(operationId = "createGarage", summary = "Register a garage in the branch catalog")
    @ApiResponse(responseCode = "201", description = "Garage created",
            content = @Content(schema = @Schema(implementation = GarageResponse.class)))
    public ResponseEntity<GarageResponse> create(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody GarageRequest request) {
        var garage = garagesUseCase.create(actor, request.branchId(), request.code(), request.description());
        return ResponseEntity.created(URI.create("/api/admin/garages/" + garage.id())).body(GarageResponse.from(garage));
    }

    @PatchMapping("/{id}")
    @Operation(operationId = "updateGarage", summary = "Edit the description or retire a garage",
            description = "A garage used by an active room cannot be retired (garage_in_use).")
    public GarageResponse update(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id, @Valid @RequestBody GarageUpdateRequest request) {
        return GarageResponse.from(garagesUseCase.update(actor, id, request.description(), request.active()));
    }
}
