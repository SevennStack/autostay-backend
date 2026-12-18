package com.sevennstack.autostay.orders.infrastructure.http.controller;

import com.sevennstack.autostay.orders.application.usecase.ProductCatalogUseCase;
import com.sevennstack.autostay.orders.infrastructure.http.dto.CategoryNameRequest;
import com.sevennstack.autostay.orders.infrastructure.http.dto.CategoryResponse;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Provides administrator operations for global product categories. */
@RestController
@RequestMapping("/api/admin/product-categories")
@Tag(name = "Product category administration", description = "Administrator-only global product categories.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "invalid_request", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "unauthorized", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "forbidden: administrator required", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404", description = "product_category_not_found", content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "product_category_name_taken", content = @Content(schema = @Schema(implementation = ApiError.class)))
})
public class AdminProductCategoriesController {
    private final ProductCatalogUseCase productCatalogUseCase;

    /** Creates the category administration controller.
     *
     * @param productCatalogUseCase product catalog application operations
     */
    public AdminProductCategoriesController(ProductCatalogUseCase productCatalogUseCase) {
        this.productCatalogUseCase = productCatalogUseCase;
    }

    /** Lists global categories for the administration screen.
     *
     * @param actor authenticated administrator
     * @return all categories in stable order
     */
    @GetMapping
    @Operation(operationId = "listProductCategories", summary = "List product categories")
    @ApiResponse(responseCode = "200", description = "Product categories", useReturnTypeSchema = true)
    public ResponseEntity<List<CategoryResponse>> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor) {
        List<CategoryResponse> responses = new ArrayList<>();
        for (var category : productCatalogUseCase.categories(actor)) {
            responses.add(CategoryResponse.from(category));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(responses);
    }

    /** Finds one category for clients following a created resource location.
     *
     * @param actor authenticated administrator
     * @param id category identifier
     * @return requested category
     */
    @GetMapping("/{id}")
    @Operation(operationId = "getProductCategory", summary = "Get a product category by ID")
    @ApiResponse(responseCode = "200", description = "Product category", useReturnTypeSchema = true)
    public ResponseEntity<CategoryResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id) {
        CategoryResponse response = CategoryResponse.from(productCatalogUseCase.administratorCategory(actor, id));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }

    /** Creates a category and returns its resource location.
     *
     * @param actor authenticated administrator
     * @param request validated category name
     * @return created category
     */
    @PostMapping
    @Operation(operationId = "createProductCategory", summary = "Create a product category")
    @ApiResponse(responseCode = "201", description = "Category created", useReturnTypeSchema = true)
    public ResponseEntity<CategoryResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody CategoryNameRequest request) {
        CategoryResponse response = CategoryResponse.from(productCatalogUseCase.createCategory(actor, request.name()));
        return ResponseEntity.created(URI.create("/api/admin/product-categories/" + response.id()))
                .cacheControl(CacheControl.noStore()).body(response);
    }

    /** Renames a category while preserving product references.
     *
     * @param actor authenticated administrator
     * @param id category identifier
     * @param request validated new category name
     * @return updated category
     */
    @PutMapping("/{id}")
    @Operation(operationId = "renameProductCategory", summary = "Rename a product category")
    @ApiResponse(responseCode = "200", description = "Category renamed", useReturnTypeSchema = true)
    public ResponseEntity<CategoryResponse> rename(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable @Positive int id, @Valid @RequestBody CategoryNameRequest request) {
        CategoryResponse response = CategoryResponse.from(
                productCatalogUseCase.renameCategory(actor, id, request.name()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }
}