package com.sevennstack.autostay.inventory.infrastructure.http.dto;

import com.sevennstack.autostay.inventory.domain.dto.StockAlert;
import java.time.Instant;

public record StockAlertResponse(int id, int branchId, int productId, String productName, int stock,
        int minimumStock, Instant createdAt, boolean resolved, Instant resolvedAt) {
    public static StockAlertResponse from(StockAlert alert) {
        return new StockAlertResponse(alert.id(), alert.branchId(), alert.productId(), alert.productName(), alert.stock(),
                alert.minimumStock(), alert.createdAt(), alert.resolved(), alert.resolvedAt());
    }
}
