package com.sevennstack.autostay.orders.infrastructure.http.dto;

import com.sevennstack.autostay.orders.application.model.CatalogProduct;
import com.sevennstack.autostay.orders.domain.dto.ProductDetails;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** Exposes the current product price and its category to catalog clients. */
public record ProductResponse(
        @Schema(example = "1") int id,
        CategoryResponse category,
        @Schema(example = "Agua pura") String name,
        @Schema(example = "12.50") BigDecimal price,
        @Schema(example = "false") boolean requiresKitchen,
        @Schema(example = "true") boolean active,
        @Schema(example = "8", nullable = true,
                description = "Available units for the caller's branch; null when no branch is assigned.") Integer stock) {
    /** Converts a product and its category details into the API representation. */
    public static ProductResponse from(ProductDetails product) {
        CategoryResponse category = new CategoryResponse(product.categoryId(), product.categoryName());
        return new ProductResponse(product.id(), category, product.name(), product.price(),
                product.requiresKitchen(), product.active(), null);
    }

    /** Converts a catalog product with its branch stock into the API representation.
     *
     * @param catalogProduct product and optional branch stock
     * @return public catalog response
     */
    public static ProductResponse fromCatalog(CatalogProduct catalogProduct) {
        ProductDetails product = catalogProduct.product();
        CategoryResponse category = new CategoryResponse(product.categoryId(), product.categoryName());
        return new ProductResponse(product.id(), category, product.name(), product.price(),
                product.requiresKitchen(), product.active(), catalogProduct.stock());
    }
}