package com.sevennstack.autostay.pricing.infrastructure.http.controller;

import com.sevennstack.autostay.pricing.application.usecase.PricingUseCase;
import com.sevennstack.autostay.pricing.infrastructure.http.dto.AdminRatesUpdateRequest;
import com.sevennstack.autostay.pricing.infrastructure.http.dto.RatesResponse;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes endpoints for reading and updating pricing configuration. */
@RestController
@RequestMapping("/api/admin/rates")
@Tag(name = "Pricing administration", description = "Administrator access to room rates and surcharge configuration.")
@SecurityRequirement(name = "bearerAuth")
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
    @Operation(operationId = "getPricingConfiguration", summary = "Get current pricing configuration")
    public ResponseEntity<RatesResponse> get(@AuthenticationPrincipal AuthenticatedUser actor) {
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
            description = "Stores new rate versions effective today; prior versions remain available for historical quotes.")
    public ResponseEntity<RatesResponse> save(@AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody AdminRatesUpdateRequest request) {
        // Convert the HTTP model before delegating the update to the use case.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(RatesResponse.from(pricingUseCase.saveRates(actor, request.toChanges())));
    }
}