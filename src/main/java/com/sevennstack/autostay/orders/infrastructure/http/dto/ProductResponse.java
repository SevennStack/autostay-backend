package com.sevennstack.autostay.orders.infrastructure.http.dto;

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
        @Schema(example = "true") boolean active) {
    /** Converts a product and its category details into the API representation. */
    public static ProductResponse from(ProductDetails product) {
        CategoryResponse category = new CategoryResponse(product.categoryId(), product.categoryName());
        return new ProductResponse(product.id(), category, product.name(), product.price(),
                product.requiresKitchen(), product.active());
    }
}