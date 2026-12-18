package com.sevennstack.autostay.orders.application.model;

import com.sevennstack.autostay.orders.domain.dto.ProductDetails;

/** Combines catalog data with branch-scoped stock for the operational product response.
 *
 * @param product product details from the catalog module
 * @param stock available units for the authenticated branch, or null when no branch is assigned
 */
public record CatalogProduct(ProductDetails product, Integer stock) {
}