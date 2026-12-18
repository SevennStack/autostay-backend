package com.sevennstack.autostay.orders.infrastructure.http.controller;

import com.sevennstack.autostay.orders.application.usecase.ProductCatalogUseCase;
import com.sevennstack.autostay.orders.infrastructure.http.dto.ProductResponse;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes active products and branch-scoped stock to users who register or prepare orders. */
@RestController
@RequestMapping("/api/catalog/products")
@Tag(name = "Product catalog", description = "Active products available to administrators, reception, and kitchen.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden: catalog reader role required", content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class ProductCatalogController {
    private final ProductCatalogUseCase productCatalogUseCase;

    /** Creates the active product catalog controller.
     *
     * @param productCatalogUseCase product catalog application operations
     */
    public ProductCatalogController(ProductCatalogUseCase productCatalogUseCase) {
        this.productCatalogUseCase = productCatalogUseCase;
    }

    /** Returns active products and the authenticated branch's stock for order screens.
     *
     * @param actor authenticated administrator, receptionist, or kitchen user
     * @return active products with current backend prices and branch stock when available
     */
    @GetMapping
    @Operation(operationId = "listActiveProducts", summary = "List active products for orders",
            description = "Available only to administrators, receptionists, and kitchen users. Inactive products are omitted.")
    @ApiResponse(responseCode = "200", description = "Active products", useReturnTypeSchema = true)
    public ResponseEntity<List<ProductResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor) {
        List<ProductResponse> responses = new ArrayList<>();
        for (var product : productCatalogUseCase.activeProducts(actor)) {
            responses.add(ProductResponse.fromCatalog(product));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(responses);
    }
}