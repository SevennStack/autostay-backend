package com.sevennstack.autostay.orders.domain.dto;

import java.math.BigDecimal;

/** Represents a product together with the category name needed by catalog clients. */
public record ProductDetails(int id, int categoryId, String categoryName, String name,
        BigDecimal price, boolean requiresKitchen, boolean active) {
}