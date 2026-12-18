package com.sevennstack.autostay.pricing.infrastructure.http.controller;

import com.sevennstack.autostay.pricing.application.usecase.PricingUseCase;
import com.sevennstack.autostay.pricing.domain.dto.PricingStayShift;
import com.sevennstack.autostay.pricing.infrastructure.http.dto.StayShiftResponse;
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
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes the configured stay-shift catalog. */
@RestController
@Tag(name = "Stay shifts", description = "Reference catalog of customer stay durations and schedules.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "unauthorized",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class StayShiftsController {
    private final PricingUseCase pricingUseCase;

    /** Creates the controller with the pricing use case.
     *
     * @param pricingUseCase pricing operations
     */
    public StayShiftsController(PricingUseCase pricingUseCase) {
        this.pricingUseCase = pricingUseCase;
    }

    /** Returns all configured stay shifts without caching the response.
     *
     * @param actor authenticated user requesting the catalog
     * @return configured stay shifts
     */
    @GetMapping("/api/stay-shifts")
    @Operation(operationId = "listStayShifts", summary = "Get the configured stay-shift catalog",
            description = "Unpaginated reference data for stay selectors. Available to administrators, managers, and receptionists; distinct from staff work shifts used for cash registers.")
    @ApiResponse(responseCode = "200", description = "Configured stay shifts", useReturnTypeSchema = true)
    public ResponseEntity<List<StayShiftResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor) {
        List<PricingStayShift> shifts = pricingUseCase.getStayShifts(actor);
        List<StayShiftResponse> response = new ArrayList<>(shifts.size());
        // Map each domain shift to the public HTTP response shape.
        for (PricingStayShift shift : shifts) {
            response.add(StayShiftResponse.from(shift));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }
}