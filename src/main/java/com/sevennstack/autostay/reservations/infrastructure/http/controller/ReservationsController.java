package com.sevennstack.autostay.reservations.infrastructure.http.controller;

import com.sevennstack.autostay.reservations.application.model.ReservationCreationResult;
import com.sevennstack.autostay.reservations.application.model.ReservationQuoteResult;
import com.sevennstack.autostay.reservations.application.usecase.ReservationsUseCase;
import com.sevennstack.autostay.reservations.domain.dto.ReservationDetails;
import com.sevennstack.autostay.reservations.domain.dto.ReservationQuery;
import com.sevennstack.autostay.reservations.infrastructure.http.dto.ReservationCreateRequest;
import com.sevennstack.autostay.reservations.infrastructure.http.dto.ReservationArrivalResponse;
import com.sevennstack.autostay.reservations.infrastructure.http.dto.ReservationCancelRequest;
import com.sevennstack.autostay.reservations.infrastructure.http.dto.ReservationCancellationResponse;
import com.sevennstack.autostay.reservations.infrastructure.http.dto.ReservationListRequest;
import com.sevennstack.autostay.reservations.infrastructure.http.dto.ReservationResponse;
import com.sevennstack.autostay.reservations.infrastructure.http.dto.ReservationQuoteRequest;
import com.sevennstack.autostay.reservations.infrastructure.http.dto.ReservationQuoteResponse;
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
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes reservation creation and branch-scoped read operations. */
@RestController
@RequestMapping("/api/reservations")
@Tag(name = "Reservations", description = "Reservation creation, deposit collection, and branch-scoped lookup.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "Invalid reservation request or arrival time",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "Role, branch, register, or cashier assignment is not allowed",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "Room, reservation, or pricing configuration not found",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "Room unavailable, reservation state or arrival deadline conflict, deposit payment issue, or customer identity conflict",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class ReservationsController {
    private final ReservationsUseCase reservationsUseCase;

    /** Creates the controller with the reservation use case.
     *
     * @param reservationsUseCase reservation operations
     */
    public ReservationsController(ReservationsUseCase reservationsUseCase) {
        this.reservationsUseCase = reservationsUseCase;
    }

    /** Returns an estimated reservation price and deposit without creating records or payments.
     *
     * @param actor authenticated receptionist
     * @param request room, stay schedule, and expected arrival
     * @return server-calculated reservation estimate
     */
    @PostMapping("/quote")
    @Operation(operationId = "quoteReservation", summary = "Quote a reservation before collecting its deposit",
            description = "Calculates the effective stay price, configured deposit, and no-show deadline. This read-only operation does not reserve the room, create a customer or reservation, or record a payment; final values are recalculated when the reservation is created.")
    @ApiResponse(responseCode = "200", description = "Reservation estimate", useReturnTypeSchema = true)
    public ResponseEntity<ReservationQuoteResponse> quote(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody ReservationQuoteRequest request) {
        ReservationQuoteResult result = reservationsUseCase.quote(actor, request.toCommand());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ReservationQuoteResponse.from(result));
    }

    /** Creates a reservation and collects the backend-calculated deposit.
     *
     * @param actor authenticated receptionist
     * @param request room, arrival, customer identifiers, and payment method
     * @return reservation and simulated deposit receipt
     */
    @PostMapping
    @Operation(operationId = "createReservation", summary = "Create a reservation with its required deposit",
            description = "The backend resolves the customer, reserves an available room, quotes the selected stay schedule using effective pricing, calculates the configured deposit, and records the full payment atomically. No client-supplied amount is accepted.")
    @ApiResponse(responseCode = "201", description = "Reservation created and deposit recorded", useReturnTypeSchema = true)
    public ResponseEntity<ReservationResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody ReservationCreateRequest request) {
        ReservationCreationResult result = reservationsUseCase.create(actor, request.toCommand());
        ReservationResponse response = ReservationResponse.from(result, actor);
        return ResponseEntity.created(URI.create("/api/reservations/" + result.reservation().id()))
                .cacheControl(CacheControl.noStore()).body(response);
    }

    /** Lists reservations in the authenticated actor's branch.
     *
     * @param actor authenticated receptionist or manager
     * @param request status filter and page options
     * @return matching reservation page
     */
    @GetMapping
    @Operation(operationId = "listReservations", summary = "List reservations in the actor's branch",
            description = "Filters by status and returns a page ordered by expected arrival. Receptionists and managers can only read reservations belonging to their assigned branch.")
    @ApiResponse(responseCode = "200", description = "Branch-scoped reservation page", useReturnTypeSchema = true)
    public ResponseEntity<PageResponse<ReservationResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject ReservationListRequest request) {
        PageResult<ReservationDetails> result = reservationsUseCase.list(actor, request.toQuery());
        List<ReservationResponse> content = new ArrayList<>();
        for (ReservationDetails reservation : result.content()) {
            content.add(ReservationResponse.from(reservation, actor));
        }
        PageResponse<ReservationResponse> response = pageResponse(result, content);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }

    /** Returns one reservation in the authenticated actor's branch.
     *
     * @param actor authenticated receptionist or manager
     * @param id reservation identifier
     * @return reservation details
     */
    @GetMapping("/{id}")
    @Operation(operationId = "getReservation", summary = "Get reservation details")
    @ApiResponse(responseCode = "200", description = "Reservation details", useReturnTypeSchema = true)
    public ResponseEntity<ReservationResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ReservationResponse.from(reservationsUseCase.get(actor, id), actor));
    }

    /** Cancels a pending reservation and optionally records a deposit refund.
     *
     * @param actor authenticated receptionist
     * @param id reservation identifier
     * @param request explicit refund choice and optional refund details
     * @return cancelled reservation and recorded refund movements
     */
    @PostMapping("/{id}/cancel")
    @Operation(operationId = "cancelReservation", summary = "Cancel a pending reservation",
            description = "The deposit is retained unless refundDeposit is true. A requested full or partial return is recorded as a separate movement linked to the original payment; the original payment is never voided or deleted.")
    @ApiResponse(responseCode = "200", description = "Reservation cancelled", useReturnTypeSchema = true)
    public ResponseEntity<ReservationCancellationResponse> cancel(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id,
            @Valid @RequestBody ReservationCancelRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                ReservationCancellationResponse.from(
                        reservationsUseCase.cancel(actor, id, request.toCommand()), actor));
    }

    /** Checks in a reservation whose configured arrival grace period is still active.
     *
     * @param actor authenticated receptionist
     * @param id reservation identifier
     * @return fulfilled reservation and linked stay
     */
    @PostMapping("/{id}/check-in")
    @Operation(operationId = "checkInReservation", summary = "Check in a reservation",
            description = "Rejects cancelled, completed, or expired reservations. Within the configured arrival grace period, the backend occupies the reserved room, resolves current check-in pricing, creates the stay linked to the reservation, and fulfills the reservation atomically.")
    @ApiResponse(responseCode = "201", description = "Reservation fulfilled and stay created", useReturnTypeSchema = true)
    public ResponseEntity<ReservationArrivalResponse> checkIn(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id) {
        ReservationArrivalResponse response = ReservationArrivalResponse.from(
                reservationsUseCase.checkIn(actor, id), actor);
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(response);
    }

    /** Converts a domain page to the shared HTTP pagination envelope. */
    private PageResponse<ReservationResponse> pageResponse(PageResult<ReservationDetails> result,
            List<ReservationResponse> content) {
        long totalPages = (result.totalElements() + result.size() - 1) / result.size();
        boolean first = result.page() == 0;
        boolean last = (long) result.page() + 1 >= totalPages;
        return new PageResponse<>(content, result.page(), result.size(), result.totalElements(),
                totalPages, first, last);
    }
}