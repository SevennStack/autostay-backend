package com.sevennstack.autostay.inventory.domain.dto;

public record OrderStockItem(int id, int branchId, int productId, int quantity, boolean consumable) {
}
