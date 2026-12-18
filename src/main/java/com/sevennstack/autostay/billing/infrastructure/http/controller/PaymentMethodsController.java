package com.sevennstack.autostay.billing.infrastructure.http.controller;

import com.sevennstack.autostay.billing.application.usecase.PaymentUseCase;
import com.sevennstack.autostay.billing.domain.dto.PaymentMethodDetails;
import com.sevennstack.autostay.billing.infrastructure.http.dto.PaymentMethodResponse;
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

/** Exposes the configured payment-method catalog. */
@RestController
@Tag(name = "Payment methods", description = "Reference catalog used to record payments and reconcile cash.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "unauthorized",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class PaymentMethodsController {
    private final PaymentUseCase paymentUseCase;

    /** Creates the controller with the payment use case.
     *
     * @param paymentUseCase payment operations
     */
    public PaymentMethodsController(PaymentUseCase paymentUseCase) {
        this.paymentUseCase = paymentUseCase;
    }

    /** Returns configured payment methods without caching the response.
     *
     * @param actor authenticated user requesting the catalog
     * @return configured methods with their cash-reconciliation flags
     */
    @GetMapping("/api/payment-methods")
    @Operation(operationId = "listPaymentMethods", summary = "Get configured payment methods",
            description = "Unpaginated reference data for payment selectors. Available to administrators, managers, and receptionists.")
    @ApiResponse(responseCode = "200", description = "Configured payment methods", useReturnTypeSchema = true)
    public ResponseEntity<List<PaymentMethodResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor) {
        List<PaymentMethodDetails> methods = paymentUseCase.listPaymentMethods(actor);
        List<PaymentMethodResponse> response = new ArrayList<>(methods.size());
        // Map each configured method to the public API shape.
        for (PaymentMethodDetails method : methods) {
            response.add(PaymentMethodResponse.from(method));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }
}