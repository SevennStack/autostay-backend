package com.sevennstack.autostay.inventory.infrastructure.http.dto;

import com.sevennstack.autostay.inventory.domain.dto.InventoryMovement;
import com.sevennstack.autostay.inventory.domain.enums.MovementType;
import java.time.Instant;

public record InventoryMovementResponse(long id, int branchId, int productId, String productName,
        MovementType type, int quantity, Integer orderItemId, int userId, Instant movedAt, String note) {
    public static InventoryMovementResponse from(InventoryMovement movement) {
        return new InventoryMovementResponse(movement.id(), movement.branchId(), movement.productId(), movement.productName(),
                movement.type(), movement.quantity(), movement.orderItemId(), movement.userId(), movement.movedAt(), movement.note());
    }
}
