package com.sevennstack.autostay.pricing.infrastructure.http.controller;

import com.sevennstack.autostay.pricing.application.usecase.PricingUseCase;
import com.sevennstack.autostay.pricing.domain.dto.StayPriceBreakdown;
import com.sevennstack.autostay.pricing.infrastructure.http.dto.PricingQuoteRequest;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes the authenticated stay price quote endpoint. */
@RestController
@RequestMapping("/api/pricing")
@Tag(name = "Pricing", description = "Price previews based on configured rates and surcharge days.")
@SecurityRequirement(name = "bearerAuth")
public class PricingController {
    private final PricingUseCase pricingUseCase;

    /** Creates the controller with the pricing use case.
     *
     * @param pricingUseCase pricing application operations
     */
    public PricingController(PricingUseCase pricingUseCase) {
        this.pricingUseCase = pricingUseCase;
    }

    /** Delegates the quote request and disables response caching.
     *
     * @param actor authenticated user requesting the quote
     * @param request quote parameters
     * @return calculated price breakdown
     */
    @PostMapping("/quote")
    @Operation(operationId = "quoteStayPrice", summary = "Calculate a stay price",
            description = "Uses the rate effective on the check-in date, applies that day's surcharge, and calculates overtime without discounts.")
    public ResponseEntity<StayPriceBreakdown> quote(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody PricingQuoteRequest request) {
        // Keep HTTP handling separate from pricing orchestration.
        StayPriceBreakdown breakdown = pricingUseCase.quote(actor, request.roomTypeId(), request.stayShiftId(),
                request.checkIn(), request.checkOut());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(breakdown);
    }
}