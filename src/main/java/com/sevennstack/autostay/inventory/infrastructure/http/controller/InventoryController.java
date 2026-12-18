package com.sevennstack.autostay.inventory.infrastructure.http.controller;

import com.sevennstack.autostay.inventory.application.usecase.InventoryUseCase;
import com.sevennstack.autostay.inventory.domain.enums.InventoryView;
import com.sevennstack.autostay.inventory.infrastructure.http.dto.InventoryListRequest;
import com.sevennstack.autostay.inventory.infrastructure.http.dto.InventoryMovementResponse;
import com.sevennstack.autostay.inventory.infrastructure.http.dto.MinimumStockRequest;
import com.sevennstack.autostay.inventory.infrastructure.http.dto.StockAlertResponse;
import com.sevennstack.autostay.inventory.infrastructure.http.dto.StockEntryRequest;
import com.sevennstack.autostay.inventory.infrastructure.http.dto.StockAdjustmentRequest;
import com.sevennstack.autostay.inventory.infrastructure.http.dto.StockItemResponse;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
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
import java.net.URI;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/inventory")
@Tag(name = "Inventory", description = "Administrator stock balances, entries, movement history and low-stock alerts by branch.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request, branch_required or negative_stock",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "Missing or expired bearer token",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "Administrator role required",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "branch_not_found, active_product_not_found or inventory_not_found",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "inventory_already_exists, product_inactive or stock_limit_exceeded",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class InventoryController {
    private final InventoryUseCase inventoryUseCase;

    public InventoryController(InventoryUseCase inventoryUseCase) {
        this.inventoryUseCase = inventoryUseCase;
    }

    @GetMapping
    @ApiResponse(responseCode = "200", description = "Page of stock balances", useReturnTypeSchema = true)
    @Operation(summary = "List stock balances", description = "Defaults: page=0, size=20 (maximum 100), sort=productName, direction=ASC. Filters: branchId, productId, q, lowStock. Includes inactive products for historical visibility. Other collection filters are rejected.")
    public ResponseEntity<PageResponse<StockItemResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject InventoryListRequest request) {
        return ok(PageResponse.from(inventoryUseCase.list(actor, request.toQuery(InventoryView.STOCK)).map(StockItemResponse::from)));
    }

    @GetMapping("/movements")
    @ApiResponse(responseCode = "200", description = "Page of stock movements", useReturnTypeSchema = true)
    @Operation(summary = "List immutable stock movements", description = "Filters: branchId, productId, q, type, from (inclusive), until (exclusive). Defaults: page=0, size=20 (maximum 100), sort=movedAt, direction=ASC. All times are UTC. Other collection filters are rejected.")
    public ResponseEntity<PageResponse<InventoryMovementResponse>> movements(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject InventoryListRequest request) {
        return ok(PageResponse.from(inventoryUseCase.movements(actor, request.toQuery(InventoryView.MOVEMENTS)).map(InventoryMovementResponse::from)));
    }

    @GetMapping("/alerts")
    @ApiResponse(responseCode = "200", description = "Page of stock alerts", useReturnTypeSchema = true)
    @Operation(summary = "List low-stock alert history", description = "Filters: branchId, productId, q, resolved, from (inclusive), until (exclusive). Defaults: page=0, size=20 (maximum 100), sort=createdAt, direction=ASC. Alert quantities are historical snapshots. Other collection filters are rejected.")
    public ResponseEntity<PageResponse<StockAlertResponse>> alerts(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @ModelAttribute @ParameterObject InventoryListRequest request) {
        return ok(PageResponse.from(inventoryUseCase.alerts(actor, request.toQuery(InventoryView.ALERTS)).map(StockAlertResponse::from)));
    }

    @GetMapping("/{branchId}/{productId}")
    @ApiResponse(responseCode = "200", description = "Stock balance", useReturnTypeSchema = true)
    @Operation(summary = "Get one stock balance")
    public ResponseEntity<StockItemResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable int branchId, @PathVariable int productId) {
        return ok(StockItemResponse.from(inventoryUseCase.get(actor, branchId, productId)));
    }

    @PostMapping("/{branchId}/{productId}")
    @Operation(summary = "Initialize a product in a branch with zero stock", description = "The product must already exist and be active. Use entries to add initial units; initialization never replaces an existing balance.")
    @ApiResponse(responseCode = "201", description = "Inventory initialized", useReturnTypeSchema = true)
    public ResponseEntity<StockItemResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable int branchId, @PathVariable int productId, @Valid @RequestBody MinimumStockRequest request) {
        var item = inventoryUseCase.create(actor, branchId, productId, request.minimumStock());
        return ResponseEntity.created(URI.create("/api/admin/inventory/" + branchId + "/" + productId))
                .cacheControl(CacheControl.noStore()).body(StockItemResponse.from(item));
    }

    @PutMapping("/{branchId}/{productId}/minimum")
    @ApiResponse(responseCode = "200", description = "Updated stock balance", useReturnTypeSchema = true)
    @Operation(summary = "Change the minimum stock and reconcile alerts")
    public ResponseEntity<StockItemResponse> minimum(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable int branchId, @PathVariable int productId, @Valid @RequestBody MinimumStockRequest request) {
        return ok(StockItemResponse.from(inventoryUseCase.setMinimum(actor, branchId, productId, request.minimumStock())));
    }

    @PostMapping("/{branchId}/{productId}/entries")
    @Operation(summary = "Add units and record an entry atomically", description = "The positive integer quantity is added under a row lock. The actor and movement time come from the server. Returns the new immutable movement.")
    @ApiResponse(responseCode = "201", description = "Entry recorded", useReturnTypeSchema = true)
    public ResponseEntity<InventoryMovementResponse> enter(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable int branchId, @PathVariable int productId, @Valid @RequestBody StockEntryRequest request) {
        return ResponseEntity.status(201).cacheControl(CacheControl.noStore()).body(InventoryMovementResponse.from(
                inventoryUseCase.enter(actor, branchId, productId, request.quantity(), request.note())));
    }

    @PostMapping("/{branchId}/{productId}/adjustments")
    @Operation(summary = "Correct stock by a signed physical-count difference",
            description = "Administrator only. Quantity must be a nonzero integer and note is required (maximum 200 characters). Updates the locked stock balance, records ADJUSTMENT and reconciles alerts atomically. Negative resulting stock returns 400 negative_stock; overflow returns 409 stock_limit_exceeded. Inactive products may be physically reconciled. Returns the movement; read the balance endpoint for the new stock and categoryName.")
    @ApiResponse(responseCode = "201", description = "Physical-count adjustment recorded", useReturnTypeSchema = true)
    public ResponseEntity<InventoryMovementResponse> adjust(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable int branchId, @PathVariable int productId, @Valid @RequestBody StockAdjustmentRequest request) {
        return ResponseEntity.status(201).cacheControl(CacheControl.noStore()).body(InventoryMovementResponse.from(
                inventoryUseCase.adjust(actor, branchId, productId, request.quantityAsInt(), request.note())));
    }

    private <T> ResponseEntity<T> ok(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
