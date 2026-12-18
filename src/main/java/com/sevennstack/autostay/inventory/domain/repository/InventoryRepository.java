package com.sevennstack.autostay.inventory.domain.repository;

import com.sevennstack.autostay.inventory.domain.dto.InventoryQuery;
import com.sevennstack.autostay.inventory.domain.dto.StockItem;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface InventoryRepository {
    PageResult<StockItem> search(InventoryQuery query);
    Optional<StockItem> find(int branchId, int productId, boolean lock);

    /** Finds the requested stock balances for one branch in a single query. */
    List<StockItem> findByBranchAndProducts(int branchId, List<Integer> productIds);
    boolean branchExists(int branchId);
    boolean activeProductExists(int productId);
    boolean create(int branchId, int productId, int minimumStock);
    void setStock(int branchId, int productId, int stock);
    void setMinimumStock(int branchId, int productId, int minimumStock);
    void reconcileAlerts(int branchId, int productId, Instant now);
}
