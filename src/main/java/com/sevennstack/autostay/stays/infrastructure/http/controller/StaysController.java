package com.sevennstack.autostay.stays.infrastructure.http.controller;

import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.infrastructure.http.dto.ApiError;
import com.sevennstack.autostay.stays.application.usecase.StaysUseCase;
import com.sevennstack.autostay.stays.infrastructure.http.dto.CheckInRequest;
import com.sevennstack.autostay.stays.infrastructure.http.dto.CheckInResponse;
import com.sevennstack.autostay.stays.infrastructure.http.dto.CheckOutRequest;
import com.sevennstack.autostay.stays.infrastructure.http.dto.CheckOutResponse;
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
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes authenticated check-in and checkout endpoints. */
@RestController
@RequestMapping("/api/stays")
@Tag(name = "Stays", description = "Check-in and stay lifecycle operations.")
@SecurityRequirement(name = "bearerAuth")
public class StaysController {
    private final StaysUseCase staysUseCase;

    /** Creates the controller with the stays use case.
     *
     * @param staysUseCase stay lifecycle operations
     */
    public StaysController(StaysUseCase staysUseCase) {
        this.staysUseCase = staysUseCase;
    }

    /** Registers a customer check-in and disables response caching.
     *
     * @param actor authenticated receptionist
     * @param request room, shift, and customer identifiers
     * @return created stay and historical pricing references
     */
    @PostMapping("/check-in")
    @Operation(operationId = "checkInStay", summary = "Check in a customer",
            description = "Receptionists check in to an available room using a configured stay shift and a customer plate, anonymous code, or both. The server records the check-in time, resolves effective rates and weekday surcharge, assigns the room, and creates the stay atomically. Scheduled shifts enforce their configured time window. Customer identifiers are normalized and linked to one customer record; conflicting identities are rejected.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Stay created", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "invalid_request, invalid identifier, or outside shift schedule",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Only receptionists may check in and only within their branch",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Room or pricing configuration not found",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Room unavailable or customer identifiers conflict",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<CheckInResponse> checkIn(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody CheckInRequest request) {
        // Keep HTTP mapping separate from the transactional check-in flow.
        CheckInResponse response = CheckInResponse.from(staysUseCase.checkIn(actor, request.toCommand()));
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(response);
    }

    /** Calculates and pays the final bill before completing the stay.
     *
     * @param actor authenticated receptionist
     * @param stayId active stay identifier
     * @param request payment method only; time and all amounts come from backend services
     * @return completed stay, charge breakdown, and simulated receipt numbers
     */
    @PostMapping("/{stayId}/check-out")
    @Operation(operationId = "checkOutStay", summary = "Check out and settle an active stay",
            description = "The backend resolves checkout time, consumption, deposit, open register, charge, payment, and room state in one transaction.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Stay completed and account settled", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "invalid_request or unsupported payment method",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "403", description = "Only receptionists may check out within their branch",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Stay or open cash register not found",
                    content = @Content(schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "409", description = "Pending orders, unsettled account, or invalid stay state",
                    content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<CheckOutResponse> checkOut(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int stayId, @Valid @RequestBody CheckOutRequest request) {
        CheckOutResponse response = CheckOutResponse.from(
                staysUseCase.checkOut(actor, stayId, request.toCommand()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }
}