package com.sevennstack.autostay.pricing.infrastructure.http.controller;

import com.sevennstack.autostay.pricing.application.usecase.PricingUseCase;
import com.sevennstack.autostay.pricing.domain.dto.RateCatalogEntry;
import com.sevennstack.autostay.pricing.infrastructure.http.dto.AdminRatesUpdateRequest;
import com.sevennstack.autostay.pricing.infrastructure.http.dto.RateListRequest;
import com.sevennstack.autostay.pricing.infrastructure.http.dto.RatesResponse;
import com.sevennstack.autostay.pricing.infrastructure.http.dto.RoomTypeRatesRequest;
import com.sevennstack.autostay.pricing.infrastructure.http.dto.RoomTypeRatesResponse;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.infrastructure.http.dto.ApiError;
import com.sevennstack.autostay.shared.infrastructure.http.dto.PageResponse;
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
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes endpoints for reading and updating pricing configuration. */
@RestController
@RequestMapping("/api/admin/rates")
@Tag(name = "Pricing administration", description = "Administrator access to room rates and surcharge configuration.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden: administrator required", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "room_type_not_found", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "overlapping_rate_period", content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class AdminRatesController {
    private final PricingUseCase pricingUseCase;

    /** Creates the controller with the pricing use case.
     *
     * @param pricingUseCase pricing application operations
     */
    public AdminRatesController(PricingUseCase pricingUseCase) {
        this.pricingUseCase = pricingUseCase;
    }

    /** Returns the current configuration without caching the response.
     *
     * @param actor authenticated administrator
     * @return current pricing configuration
     */
    @GetMapping
    @Operation(operationId = "getPricingConfiguration", summary = "Get current pricing configuration",
            description = "Small complete configuration snapshot for the editor: three types, four shifts, 15 prices and seven surcharge days. Not a findAll collection; accepts no filters or pagination. Currency is GTQ; dates use UTC.")
    @ApiResponse(responseCode = "200", description = "Current configuration snapshot", useReturnTypeSchema = true)
    public ResponseEntity<RatesResponse> get(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(RatesResponse.from(pricingUseCase.getRates(actor)));
    }

    /** Validates and stores a pricing configuration update.
     *
     * @param actor authenticated administrator
     * @param request new pricing values
     * @return saved pricing configuration
     */
    @PutMapping
    @Operation(operationId = "updatePricingConfiguration", summary = "Update room rates and surcharge percentages",
            description = "Requires all room-type/shift pairs, one overtime price per type and all seven weekdays, without duplicates. Saves atomically effective today (UTC); earlier periods are closed, same-day versions are replaced. Surcharges are current weekday configuration, not historically versioned.")
    @ApiResponse(responseCode = "200", description = "Saved configuration", useReturnTypeSchema = true)
    public ResponseEntity<RatesResponse> save(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody AdminRatesUpdateRequest request) {
        // Convert the HTTP model before delegating the update to the use case.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(RatesResponse.from(pricingUseCase.saveRates(actor, request.toChanges())));
    }

    @GetMapping("/catalog")
    @Operation(operationId = "listRateCatalog", summary = "Find all effective rates with filtering and pagination",
            description = "Includes SHIFT and OVERTIME prices in GTQ. Filters combine with AND; default date=today UTC, page=0, size=20 (maximum 100), sort=roomTypeId, direction=ASC. A stayShiftId filter excludes overtime. Ties use kind and id; unknown positive filter IDs produce an empty page.")
    @ApiResponse(responseCode = "200", description = "Effective rate page", useReturnTypeSchema = true)
    public ResponseEntity<PageResponse<RateCatalogEntry>> findAll(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject RateListRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(PageResponse.from(pricingUseCase.findAll(actor, request.toQuery())));
    }

    @GetMapping("/room-types/{roomTypeId}")
    @Operation(operationId = "getRoomTypeRates", summary = "Get current shift and overtime prices for one room type")
    @ApiResponse(responseCode = "200", description = "Room-type configuration; overtime may be null if unconfigured", useReturnTypeSchema = true)
    public ResponseEntity<RoomTypeRatesResponse> getRoomType(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int roomTypeId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(RoomTypeRatesResponse.from(pricingUseCase.getRoomTypeRates(actor, roomTypeId)));
    }

    @PutMapping("/room-types/{roomTypeId}")
    @Operation(operationId = "updateRoomTypeRates", summary = "Define all five prices for one room type",
            description = "Requires one price for each configured shift plus hourlyAmount. Creates missing current prices or versions changed prices effective today (UTC), without changing other room types or weekday surcharges. No filters or pagination.")
    @ApiResponse(responseCode = "200", description = "Saved room-type configuration", useReturnTypeSchema = true)
    public ResponseEntity<RoomTypeRatesResponse> saveRoomType(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int roomTypeId, @Valid @RequestBody RoomTypeRatesRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(RoomTypeRatesResponse.from(pricingUseCase.saveRoomTypeRates(actor, roomTypeId,
                        request.toChanges(roomTypeId))));
    }
}
