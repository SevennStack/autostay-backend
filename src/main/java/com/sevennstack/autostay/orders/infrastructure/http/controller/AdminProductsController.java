package com.sevennstack.autostay.orders.infrastructure.http.controller;

import com.sevennstack.autostay.orders.application.usecase.ProductCatalogUseCase;
import com.sevennstack.autostay.orders.infrastructure.http.dto.ProductActiveRequest;
import com.sevennstack.autostay.orders.infrastructure.http.dto.ProductRequest;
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
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Provides administrator operations for products and their current prices. */
@RestController
@RequestMapping("/api/admin/products")
@Tag(name = "Product administration", description = "Administrator-only product catalog and current prices.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden: administrator required", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "product_not_found or product_category_not_found", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "product_name_taken", content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class AdminProductsController {
    private final ProductCatalogUseCase productCatalogUseCase;

    /** Creates the product administration controller.
     *
     * @param productCatalogUseCase product catalog application operations
     */
    public AdminProductsController(ProductCatalogUseCase productCatalogUseCase) {
        this.productCatalogUseCase = productCatalogUseCase;
    }

    /** Lists all products, including inactive entries, for administration.
     *
     * @param actor authenticated administrator
     * @return complete product catalog
     */
    @GetMapping
    @Operation(operationId = "listAdminProducts", summary = "List active and inactive products")
    @ApiResponse(responseCode = "200", description = "Products", useReturnTypeSchema = true)
    public ResponseEntity<List<ProductResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor) {
        List<ProductResponse> responses = new ArrayList<>();
        for (var product : productCatalogUseCase.administratorProducts(actor)) {
            responses.add(ProductResponse.from(product));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(responses);
    }

    /** Finds one product, including an inactive product.
     *
     * @param actor authenticated administrator
     * @param id product identifier
     * @return requested product
     */
    @GetMapping("/{id}")
    @Operation(operationId = "getAdminProduct", summary = "Get a product by ID")
    @ApiResponse(responseCode = "200", description = "Product", useReturnTypeSchema = true)
    public ResponseEntity<ProductResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id) {
        ProductResponse response = ProductResponse.from(productCatalogUseCase.administratorProduct(actor, id));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }

    /** Creates an active product from the validated catalog fields.
     *
     * @param actor authenticated administrator
     * @param request new product fields
     * @return created product
     */
    @PostMapping
    @Operation(operationId = "createProduct", summary = "Create an active product")
    @ApiResponse(responseCode = "201", description = "Product created", useReturnTypeSchema = true)
    public ResponseEntity<ProductResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody ProductRequest request) {
        ProductResponse response = ProductResponse.from(productCatalogUseCase.createProduct(actor,
                request.categoryId(), request.name(), request.price(), request.requiresKitchen()));
        return ResponseEntity.created(URI.create("/api/admin/products/" + response.id()))
                .cacheControl(CacheControl.noStore()).body(response);
    }

    /** Updates the editable fields of a product.
     *
     * @param actor authenticated administrator
     * @param id product identifier
     * @param request replacement product fields
     * @return updated product
     */
    @PutMapping("/{id}")
    @Operation(operationId = "updateProduct", summary = "Update product category, name, price, and kitchen requirement")
    @ApiResponse(responseCode = "200", description = "Product updated", useReturnTypeSchema = true)
    public ResponseEntity<ProductResponse> update(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id, @Valid @RequestBody ProductRequest request) {
        ProductResponse response = ProductResponse.from(productCatalogUseCase.updateProduct(actor, id,
                request.categoryId(), request.name(), request.price(), request.requiresKitchen()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }

    /** Changes whether a product is available to reception and kitchen.
     *
     * @param actor authenticated administrator
     * @param id product identifier
     * @param request desired active state
     * @return updated product
     */
    @PatchMapping("/{id}/active")
    @Operation(operationId = "setProductActive", summary = "Activate or deactivate a product")
    @ApiResponse(responseCode = "200", description = "Product availability updated", useReturnTypeSchema = true)
    public ResponseEntity<ProductResponse> setActive(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id, @Valid @RequestBody ProductActiveRequest request) {
        ProductResponse response = ProductResponse.from(
                productCatalogUseCase.setProductActive(actor, id, request.active()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }
}