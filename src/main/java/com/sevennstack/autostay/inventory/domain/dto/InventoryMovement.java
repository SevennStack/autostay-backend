package com.sevennstack.autostay.inventory.domain.dto;

import com.sevennstack.autostay.inventory.domain.enums.MovementType;
import java.time.Instant;

public record InventoryMovement(long id, int branchId, int productId, String productName,
        MovementType type, int quantity, Integer orderItemId, int userId, Instant movedAt, String note) {
}
