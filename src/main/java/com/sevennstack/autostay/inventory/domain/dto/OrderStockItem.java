package com.sevennstack.autostay.inventory.domain.dto;

/** Projects the order item fields inventory needs to deduct or compensate stock. */
public record OrderStockItem(int id, int branchId, int productId, int quantity,
        boolean consumable, boolean cancelable) {
}
