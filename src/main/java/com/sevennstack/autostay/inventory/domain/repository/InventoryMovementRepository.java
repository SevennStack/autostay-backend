package com.sevennstack.autostay.inventory.domain.repository;

import com.sevennstack.autostay.inventory.domain.dto.InventoryMovement;
import com.sevennstack.autostay.inventory.domain.dto.InventoryQuery;
import com.sevennstack.autostay.inventory.domain.dto.OrderStockItem;
import com.sevennstack.autostay.inventory.domain.enums.MovementType;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.time.Instant;
import java.util.Optional;

public interface InventoryMovementRepository {
    PageResult<InventoryMovement> search(InventoryQuery query);
    InventoryMovement create(int branchId, int productId, MovementType type, int quantity,
            Integer orderItemId, int userId, Instant now, String note);
    Optional<OrderStockItem> lockOrderItem(int orderItemId);
    Optional<InventoryMovement> findExitByOrderItem(int orderItemId);
}
