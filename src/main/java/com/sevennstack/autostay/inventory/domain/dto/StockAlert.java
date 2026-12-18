package com.sevennstack.autostay.inventory.domain.dto;

import java.time.Instant;

public record StockAlert(int id, int branchId, int productId, String productName, int stock,
        int minimumStock, Instant createdAt, boolean resolved, Instant resolvedAt) {
}
