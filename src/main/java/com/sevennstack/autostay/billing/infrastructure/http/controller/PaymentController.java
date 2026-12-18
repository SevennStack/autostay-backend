package com.sevennstack.autostay.billing.infrastructure.http.controller;

import com.sevennstack.autostay.billing.application.usecase.PaymentUseCase;
import com.sevennstack.autostay.billing.domain.dto.PaymentResult;
import com.sevennstack.autostay.billing.infrastructure.http.dto.PaymentRequest;
import com.sevennstack.autostay.billing.infrastructure.http.dto.PaymentResponse;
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
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes payment recording and audited voiding operations. */
@RestController
@RequestMapping("/api/payments")
@Tag(name = "Payments", description = "Installment payments for issued charges and pending reservation deposits.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request, unsupported method, or payment exceeds balance", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden by role, branch, or register assignment", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "payment target, payment, or cash register not found", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "target not payable, register closed, or payment already settled/voided", content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class PaymentController {
    private final PaymentUseCase paymentUseCase;

    /** Creates the controller with the payment use case.
     *
     * @param paymentUseCase payment operations
     */
    public PaymentController(PaymentUseCase paymentUseCase) {
        this.paymentUseCase = paymentUseCase;
    }

    /** Records a payment installment against an issued charge.
     *
     * @param actor authenticated receptionist
     * @param chargeId charge identifier
     * @param request amount, method, and receiving open register
     * @return payment and simulated receipt with the updated balance
     */
    @PostMapping("/charges/{chargeId}")
    @Operation(operationId = "recordChargePayment", summary = "Record a payment against an issued charge",
            description = "Allows partial and successive payments using configured methods. The backend uses charge.total, which already includes any applied reservation deposit, and rejects amounts above the remaining balance.")
    @ApiResponse(responseCode = "201", description = "Payment recorded with simulated receipt and remaining balance", useReturnTypeSchema = true)
    public ResponseEntity<PaymentResponse> recordChargePayment(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int chargeId, @Valid @RequestBody PaymentRequest request) {
        PaymentResult result = paymentUseCase.recordChargePayment(actor, chargeId, request.toCommand());
        return ResponseEntity.status(201).cacheControl(CacheControl.noStore())
                .body(PaymentResponse.from(result));
    }

    /** Records a payment installment against the pending reservation deposit.
     *
     * @param actor authenticated receptionist
     * @param reservationId reservation identifier
     * @param request amount, method, and receiving open register
     * @return payment and simulated receipt with the updated deposit balance
     */
    @PostMapping("/reservations/{reservationId}")
    @Operation(operationId = "recordReservationPayment", summary = "Record a payment against a reservation deposit",
            description = "The amount is limited to the unpaid deposit stored for a pending reservation; a client-provided subtotal is never used.")
    @ApiResponse(responseCode = "201", description = "Deposit payment recorded with simulated receipt and remaining balance", useReturnTypeSchema = true)
    public ResponseEntity<PaymentResponse> recordReservationPayment(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int reservationId, @Valid @RequestBody PaymentRequest request) {
        PaymentResult result = paymentUseCase.recordReservationPayment(actor, reservationId,
                request.toCommand());
        return ResponseEntity.status(201).cacheControl(CacheControl.noStore())
                .body(PaymentResponse.from(result));
    }

    /** Voids an existing payment while preserving its original row and audit history.
     *
     * @param actor authenticated cashier or branch manager
     * @param paymentId payment identifier
     * @return updated payment state and restored target balance
     */
    @PostMapping("/{paymentId}/void")
    @Operation(operationId = "voidPayment", summary = "Void a payment without deleting its record",
            description = "Receptionists assigned to the register or branch managers may void a payment only while its original register is open. Reopen a closed register first; voided payments no longer affect the target balance or expected cash.")
    @ApiResponse(responseCode = "200", description = "Payment voided with updated balance", useReturnTypeSchema = true)
    public ResponseEntity<PaymentResponse> voidPayment(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int paymentId) {
        PaymentResult result = paymentUseCase.voidPayment(actor, paymentId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(PaymentResponse.from(result));
    }
}