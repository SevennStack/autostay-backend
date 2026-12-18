package com.sevennstack.autostay.inventory.domain.dto;

public record StockItem(int branchId, int productId, String productName, boolean productActive,
        int stock, int minimumStock, boolean lowStock, String categoryName) {
}
