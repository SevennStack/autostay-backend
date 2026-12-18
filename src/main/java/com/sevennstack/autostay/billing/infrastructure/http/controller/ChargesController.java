package com.sevennstack.autostay.billing.infrastructure.http.controller;

import com.sevennstack.autostay.billing.application.usecase.BillingUseCase;
import com.sevennstack.autostay.billing.domain.dto.ChargeDetails;
import com.sevennstack.autostay.billing.infrastructure.http.dto.ChargeHistoryResponse;
import com.sevennstack.autostay.billing.infrastructure.http.dto.ChargeListRequest;
import com.sevennstack.autostay.billing.infrastructure.http.dto.ChargeResponse;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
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
import java.util.ArrayList;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes branch-scoped charge history and receipt details. */
@RestController
@RequestMapping("/api/charges")
@Tag(name = "Charges", description = "Paginated charge history and simulated receipt lookup.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden by role, branch, or register scope", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "charge_not_found", content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class ChargesController {
    private final BillingUseCase billingUseCase;

    /** Creates the controller with the billing use case.
     *
     * @param billingUseCase charge history operations
     */
    public ChargesController(BillingUseCase billingUseCase) {
        this.billingUseCase = billingUseCase;
    }

    /** Lists charges visible to the authenticated user.
     *
     * @param actor authenticated receptionist or branch manager
     * @param request charge filters and pagination
     * @return scoped charge history page
     */
    @GetMapping
    @Operation(operationId = "listCharges", summary = "List branch charge history",
            description = "Reception sees charges from its current open register. Managers see charges from their assigned branch. Filters combine with AND; from and to are inclusive ISO-8601 timestamps with timezone. Results are newest first; page defaults to 0 and size to 15, with a maximum size of 100.")
    @ApiResponse(responseCode = "200", description = "Paginated charges with payment history", useReturnTypeSchema = true)
    public ResponseEntity<PageResponse<ChargeHistoryResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject ChargeListRequest request) {
        PageResult<ChargeDetails> result = billingUseCase.listCharges(actor, request.toQuery());
        List<ChargeHistoryResponse> content = new ArrayList<>();
        for (ChargeDetails charge : result.content()) {
            content.add(ChargeHistoryResponse.from(charge));
        }
        PageResult<ChargeHistoryResponse> responsePage = new PageResult<>(content,
                result.page(), result.size(), result.totalElements());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(PageResponse.from(responsePage));
    }

    /** Returns the complete receipt and its payment history.
     *
     * @param actor authenticated receptionist or branch manager
     * @param chargeId charge identifier
     * @return complete simulated receipt
     */
    @GetMapping("/{chargeId}")
    @Operation(operationId = "getCharge", summary = "Get a complete charge receipt",
            description = "Reception can retrieve receipts from its current open register. Managers can retrieve receipts from their assigned branch. Non-voided payments determine the remaining balance.")
    @ApiResponse(responseCode = "200", description = "Complete receipt and payment history", useReturnTypeSchema = true)
    public ResponseEntity<ChargeResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int chargeId) {
        ChargeDetails charge = billingUseCase.getCharge(actor, chargeId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ChargeResponse.from(charge));
    }
}