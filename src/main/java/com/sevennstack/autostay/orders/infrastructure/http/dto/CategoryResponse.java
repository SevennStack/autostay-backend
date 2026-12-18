package com.sevennstack.autostay.orders.infrastructure.http.dto;

import com.sevennstack.autostay.orders.domain.dto.ProductCategory;
import io.swagger.v3.oas.annotations.media.Schema;

/** Exposes a product category without database-specific details. */
public record CategoryResponse(
        @Schema(example = "1") int id,
        @Schema(example = "Bebidas") String name) {
    /** Converts a domain category into its HTTP response representation. */
    public static CategoryResponse from(ProductCategory category) {
        return new CategoryResponse(category.id(), category.name());
    }
}