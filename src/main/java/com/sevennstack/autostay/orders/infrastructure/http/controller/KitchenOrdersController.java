package com.sevennstack.autostay.orders.infrastructure.http.controller;

import com.sevennstack.autostay.orders.application.usecase.OrdersUseCase;
import com.sevennstack.autostay.orders.infrastructure.http.dto.KitchenOrderStatusRequest;
import com.sevennstack.autostay.orders.infrastructure.http.dto.OrderResponse;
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
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Provides branch-scoped kitchen order queues and status transitions. */
@RestController
@RequestMapping("/api/kitchen/orders")
@Tag(name = "Kitchen orders", description = "Kitchen preparation and delivery workflow.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden: kitchen role required or branch mismatch", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "order_not_found", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "invalid_order_transition", content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class KitchenOrdersController {
    private final OrdersUseCase ordersUseCase;

    /** Creates the kitchen order controller.
     *
     * @param ordersUseCase order application operations
     */
    public KitchenOrdersController(OrdersUseCase ordersUseCase) {
        this.ordersUseCase = ordersUseCase;
    }

    /** Lists pending and preparing orders for the authenticated branch.
     *
     * @param actor authenticated kitchen user
     * @return oldest open orders first
     */
    @GetMapping
    @Operation(operationId = "listKitchenOrders", summary = "List open kitchen orders")
    @ApiResponse(responseCode = "200", description = "Open kitchen orders", useReturnTypeSchema = true)
    public ResponseEntity<List<OrderResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor) {
        List<OrderResponse> responses = new ArrayList<>();
        for (var order : ordersUseCase.kitchenOrders(actor)) {
            responses.add(OrderResponse.from(order));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(responses);
    }

    /** Advances an order from pending to preparing or preparing to delivered.
     *
     * @param actor authenticated kitchen user
     * @param orderId order identifier
     * @param request requested next status
     * @return updated order with backend delivery user and time
     */
    @PatchMapping("/{orderId}/status")
    @Operation(operationId = "updateKitchenOrderStatus", summary = "Advance a kitchen order")
    @ApiResponse(responseCode = "200", description = "Order status updated", useReturnTypeSchema = true)
    public ResponseEntity<OrderResponse> updateStatus(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int orderId, @Valid @RequestBody KitchenOrderStatusRequest request) {
        OrderResponse response = OrderResponse.from(
                ordersUseCase.updateKitchenStatus(actor, orderId, request.status()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }
}