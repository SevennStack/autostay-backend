package com.sevennstack.autostay.billing.infrastructure.http.controller;

import com.sevennstack.autostay.billing.application.usecase.CashRegisterUseCase;
import com.sevennstack.autostay.billing.domain.dto.CashRegisterDetails;
import com.sevennstack.autostay.billing.domain.dto.CashRegisterSummary;
import com.sevennstack.autostay.billing.infrastructure.http.dto.CashRegisterListRequest;
import com.sevennstack.autostay.billing.infrastructure.http.dto.CashRegisterResponse;
import com.sevennstack.autostay.billing.infrastructure.http.dto.CashRegisterSummaryResponse;
import com.sevennstack.autostay.billing.infrastructure.http.dto.CloseCashRegisterRequest;
import com.sevennstack.autostay.billing.infrastructure.http.dto.OpenCashRegisterRequest;
import com.sevennstack.autostay.billing.infrastructure.http.dto.ReopenCashRegisterRequest;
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
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes opening, reconciliation, closing, and reopening operations for cash registers. */
@RestController
@RequestMapping("/api/cash-registers")
@Tag(name = "Cash registers", description = "Branch-scoped register operations for reception and managers.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request or closing_comment_required_for_difference", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "cash_register_not_found or staff_shift_not_found", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "cash_register_already_open, cash_register_not_open, or cash_register_not_closed", content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class CashRegisterController {
    private final CashRegisterUseCase cashRegisterUseCase;

    /** Creates the controller with the cash-register use case.
     *
     * @param cashRegisterUseCase cash-register operations
     */
    public CashRegisterController(CashRegisterUseCase cashRegisterUseCase) {
        this.cashRegisterUseCase = cashRegisterUseCase;
    }

    /** Opens the authenticated receptionist's register for a configured staff shift.
     *
     * @param actor authenticated receptionist
     * @param request opening details
     * @return created register
     */
    @PostMapping
    @Operation(operationId = "openCashRegister", summary = "Open the receptionist's cash register",
            description = "Uses the receptionist's assigned branch and a staff_shift row already configured in the database. A second open register for the same receptionist and staff shift is rejected.")
    @ApiResponse(responseCode = "201", description = "Register opened", useReturnTypeSchema = true)
    public ResponseEntity<CashRegisterResponse> open(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody OpenCashRegisterRequest request) {
        CashRegisterDetails result = cashRegisterUseCase.open(actor, request.staffShiftId(), request.openingAmount());
        return ResponseEntity.created(URI.create("/api/cash-registers/" + result.id()))
                .cacheControl(CacheControl.noStore()).body(CashRegisterResponse.from(result));
    }

    /** Returns the authenticated receptionist's current open register.
     *
     * @param actor authenticated receptionist
     * @return current register
     */
    @GetMapping("/current")
    @Operation(operationId = "getCurrentCashRegister", summary = "Get the receptionist's current open register")
    @ApiResponse(responseCode = "200", description = "Current open register", useReturnTypeSchema = true)
    public ResponseEntity<CashRegisterResponse> getCurrent(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(CashRegisterResponse.from(cashRegisterUseCase.getCurrent(actor)));
    }

    /** Lists cash registers in the actor's branch with database pagination.
     *
     * @param actor authenticated receptionist or manager
     * @param request filters and page options
     * @return visible page of branch registers
     */
    @GetMapping
    @Operation(operationId = "listCashRegisters", summary = "List branch cash registers",
            description = "Reception sees only its own registers; managers see all registers at their assigned branch. Filters combine with AND; page defaults to 0, size to 20 (maximum 100), sort defaults to openedAt, and ties use id.")
    @ApiResponse(responseCode = "200", description = "Branch registers", useReturnTypeSchema = true)
    public ResponseEntity<PageResponse<CashRegisterResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject CashRegisterListRequest request) {
        var result = cashRegisterUseCase.list(actor, request.toQuery());
        List<CashRegisterResponse> responseContent = new ArrayList<>();
        for (CashRegisterDetails register : result.content()) {
            responseContent.add(CashRegisterResponse.from(register));
        }
        PageResult<CashRegisterResponse> responsePage = new PageResult<>(responseContent, result.page(),
                result.size(), result.totalElements());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(PageResponse.from(responsePage));
    }

    /** Returns one register to its receptionist or branch manager.
     *
     * @param actor authenticated receptionist or manager
     * @param id register identifier
     * @return requested register
     */
    @GetMapping("/{id}")
    @Operation(operationId = "getCashRegister", summary = "Get one cash register")
    @ApiResponse(responseCode = "200", description = "Cash register details", useReturnTypeSchema = true)
    public ResponseEntity<CashRegisterResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(CashRegisterResponse.from(cashRegisterUseCase.get(actor, id)));
    }

    /** Previews the expected cash for an open register before reconciliation.
     *
     * @param actor authenticated register owner or branch manager
     * @param id register identifier
     * @return server-calculated cash summary
     */
    @GetMapping("/{id}/summary")
    @Operation(operationId = "previewCashRegisterClose", summary = "Preview expected cash before closing",
            description = "Returns the opening float, cash totals, and payment/refund totals by method. Only cash methods affect expectedCash; close recalculates the drawer total before saving.")
    @ApiResponse(responseCode = "200", description = "Cash-register summary", useReturnTypeSchema = true)
    public ResponseEntity<CashRegisterSummaryResponse> previewClose(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id) {
        CashRegisterSummary result = cashRegisterUseCase.previewClose(actor, id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(CashRegisterSummaryResponse.from(result));
    }

    /** Closes a register and stores its cash reconciliation.
     *
     * @param actor owning receptionist or branch manager
     * @param id register identifier
     * @param request counted amount and optional difference explanation
     * @return closed register
     */
    @PostMapping("/{id}/close")
    @Operation(operationId = "closeCashRegister", summary = "Close and reconcile a cash register",
            description = "Expected cash is opening_amount plus non-voided payments whose method is marked is_cash. A comment is required for any difference.")
    @ApiResponse(responseCode = "200", description = "Closed register and reconciliation", useReturnTypeSchema = true)
    public ResponseEntity<CashRegisterResponse> close(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id, @Valid @RequestBody CloseCashRegisterRequest request) {
        CashRegisterDetails result = cashRegisterUseCase.close(actor, id, request.declaredCash(),
                request.closingComment());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(CashRegisterResponse.from(result));
    }

    /** Reopens a closed register, a manager-only operation.
     *
     * @param actor authenticated branch manager
     * @param id register identifier
     * @param request required reason
     * @return reopened register
     */
    @PostMapping("/{id}/reopen")
    @Operation(operationId = "reopenCashRegister", summary = "Reopen a closed cash register",
            description = "Managers only. Stores the prior closing difference and reason in cash_register_reopening before reopening the register.")
    @ApiResponse(responseCode = "200", description = "Reopened register", useReturnTypeSchema = true)
    public ResponseEntity<CashRegisterResponse> reopen(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id, @Valid @RequestBody ReopenCashRegisterRequest request) {
        CashRegisterDetails result = cashRegisterUseCase.reopen(actor, id, request.reason());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(CashRegisterResponse.from(result));
    }
}