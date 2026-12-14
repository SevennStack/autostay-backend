package com.sevennstack.autostay.rooms.infrastructure.http.controller;

import com.sevennstack.autostay.rooms.application.usecase.RoomTypesUseCase;
import com.sevennstack.autostay.rooms.domain.dto.RoomType;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.infrastructure.http.dto.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Room types", description = "Small reference catalog: Standard, Jacuzzi and Suite.")
@SecurityRequirement(name = "bearerAuth")
public class RoomTypesController {
    private final RoomTypesUseCase roomTypesUseCase;

    public RoomTypesController(RoomTypesUseCase roomTypesUseCase) {
        this.roomTypesUseCase = roomTypesUseCase;
    }

    @GetMapping("/api/room-types")
    @Operation(operationId = "listRoomTypes", summary = "Get the complete small room type catalog",
            description = "Intentionally unpaginated reference data for selectors; not a growing operational list.")
    @ApiResponse(responseCode = "200", description = "Room types and features", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "403", description = "forbidden", content = @Content(schema = @Schema(implementation = ApiError.class)))
    public List<RoomType> catalog(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor) {
        return roomTypesUseCase.catalog(actor);
    }
}
