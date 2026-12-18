package com.sevennstack.autostay.orders.infrastructure.http.controller;

import com.sevennstack.autostay.orders.application.usecase.OrdersUseCase;
import com.sevennstack.autostay.orders.domain.enums.OrderStatus;
import com.sevennstack.autostay.orders.infrastructure.http.dto.CreateOrderRequest;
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
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Provides reception order creation, lookup, and cancellation endpoints. */
@RestController
@RequestMapping("/api")
@Tag(name = "Orders", description = "Reception order entry and stay consumption management.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden: receptionist required or branch mismatch", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "stay_not_found or order_not_found", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "inactive stay/product, insufficient stock, duplicate item, or invalid order state", content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class OrdersController {
    private final OrdersUseCase ordersUseCase;

    /** Creates the reception order controller.
     *
     * @param ordersUseCase order application operations
     */
    public OrdersController(OrdersUseCase ordersUseCase) {
        this.ordersUseCase = ordersUseCase;
    }

    /** Creates an order with current catalog prices and an inventory deduction.
     *
     * @param actor authenticated receptionist
     * @param request validated stay, origin, and product quantities
     * @return created order and historical price snapshots
     */
    @PostMapping("/orders")
    @Operation(operationId = "createOrder", summary = "Create an order for an active stay",
            description = "The backend resolves prices from the active product catalog and deducts stock transactionally.")
    @ApiResponse(responseCode = "201", description = "Order created", useReturnTypeSchema = true)
    public ResponseEntity<OrderResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody CreateOrderRequest request) {
        OrderResponse response = OrderResponse.from(ordersUseCase.createOrder(actor, request.toCommand()));
        return ResponseEntity.created(URI.create("/api/orders/" + response.id()))
                .cacheControl(CacheControl.noStore()).body(response);
    }

    /** Lists all orders attached to a stay in the caller's branch.
     *
     * @param actor authenticated receptionist
     * @param stayId stay identifier
     * @return stay orders in chronological order
     */
    @GetMapping("/stays/{stayId}/orders")
    @Operation(operationId = "listStayOrders", summary = "List orders for a stay")
    @ApiResponse(responseCode = "200", description = "Stay orders", useReturnTypeSchema = true)
    public ResponseEntity<List<OrderResponse>> listForStay(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int stayId) {
        List<OrderResponse> responses = new ArrayList<>();
        for (var order : ordersUseCase.ordersForStay(actor, stayId)) {
            responses.add(OrderResponse.from(order));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(responses);
    }

    /** Lists orders in the authenticated receptionist's branch.
     *
     * @param actor authenticated receptionist
     * @param status optional order status
     * @return branch orders in chronological order
     */
    @GetMapping("/orders")
    @Operation(operationId = "listBranchOrders", summary = "List branch orders",
            description = "Receptionists see orders from their assigned branch. The optional status filter accepts PENDING, PREPARING, DELIVERED, or CANCELLED.")
    @ApiResponse(responseCode = "200", description = "Branch orders", useReturnTypeSchema = true)
    public ResponseEntity<List<OrderResponse>> listByStatus(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(name = "status", required = false) OrderStatus status) {
        List<OrderResponse> responses = new ArrayList<>();
        for (var order : ordersUseCase.ordersForBranch(actor, status)) {
            responses.add(OrderResponse.from(order));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(responses);
    }

    /** Retrieves one order in the caller's branch.
     *
     * @param actor authenticated receptionist
     * @param orderId order identifier
     * @return requested order
     */
    @GetMapping("/orders/{orderId}")
    @Operation(operationId = "getOrder", summary = "Get an order by ID")
    @ApiResponse(responseCode = "200", description = "Order", useReturnTypeSchema = true)
    public ResponseEntity<OrderResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int orderId) {
        OrderResponse response = OrderResponse.from(ordersUseCase.order(actor, orderId));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }

    /** Cancels an undelivered order and returns its stock through Inventory.
     *
     * @param actor authenticated receptionist
     * @param orderId order identifier
     * @return cancelled order
     */
    @PostMapping("/orders/{orderId}/cancel")
    @Operation(operationId = "cancelOrder", summary = "Cancel an undelivered order",
            description = "Delivered or already charged orders cannot be cancelled; stock return is recorded as an ENTRY movement.")
    @ApiResponse(responseCode = "200", description = "Order cancelled", useReturnTypeSchema = true)
    public ResponseEntity<OrderResponse> cancel(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int orderId) {
        OrderResponse response = OrderResponse.from(ordersUseCase.cancelOrder(actor, orderId));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }
}