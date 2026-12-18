package com.sevennstack.autostay.inventory.infrastructure.http.dto;

import com.sevennstack.autostay.inventory.domain.dto.StockItem;

public record StockItemResponse(int branchId, int productId, String productName, boolean productActive,
        int stock, int minimumStock, boolean lowStock, String categoryName) {
    public static StockItemResponse from(StockItem item) {
        return new StockItemResponse(item.branchId(), item.productId(), item.productName(), item.productActive(),
                item.stock(), item.minimumStock(), item.lowStock(), item.categoryName());
    }
}
